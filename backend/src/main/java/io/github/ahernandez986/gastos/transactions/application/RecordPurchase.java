package io.github.ahernandez986.gastos.transactions.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.CurrentSessions;
import io.github.ahernandez986.gastos.cards.AccountDays;
import io.github.ahernandez986.gastos.cards.AccountDays.AccountDay;
import io.github.ahernandez986.gastos.transactions.application.PurchaseConflictException.Reason;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import io.github.ahernandez986.gastos.transactions.domain.InvalidPurchaseException;
import io.github.ahernandez986.gastos.transactions.domain.Purchase;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records a purchase of the authenticated user. Every date is the one of Mexico City. */
@Service
public class RecordPurchase {

	private static final ZoneId ZONE = ZoneId.of("America/Mexico_City");

	/** Nobody makes so many by hand, and it keeps anyone from filling the database. */
	private static final int MAX_PER_DAY = 200;

	private final CurrentSessions sessions;

	private final AccountDays accounts;

	private final TransactionStore transactions;

	private final Clock clock;

	RecordPurchase(CurrentSessions sessions, AccountDays accounts, TransactionStore transactions, Clock clock) {
		this.sessions = sessions;
		this.accounts = accounts;
		this.transactions = transactions;
		this.clock = clock;
	}

	/**
	 * @param periodNumber the period of the account that it counts in
	 * @param created false if the same request had already recorded it
	 */
	public record Recorded(Stored transaction, int periodNumber, boolean created) {
	}

	/**
	 * The lock of the user makes simultaneous requests wait, so the same one never records two purchases,
	 * and nobody deletes the account or the card meanwhile.
	 * @throws AccountNotFoundException if the account or the card is not of the user
	 * @throws PurchaseConflictException if it cannot be recorded in that account now
	 */
	@Transactional
	public Recorded add(UUID userId, UUID sessionId, UUID requestId, Purchase purchase) {
		sessions.requireOpenAndLockUser(userId, sessionId);
		Optional<Stored> existing = transactions.findByRequest(userId, requestId);
		// Before the other checks: the account may have changed since the first attempt.
		if (existing.isPresent()) {
			if (!existing.get().purchase().equals(purchase)) {
				throw new PurchaseConflictException(Reason.ALREADY_CREATED);
			}
			return new Recorded(existing.get(), account(userId, purchase).periodNumber(), false);
		}
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, ZONE);
		// Before looking for its period, which goes through every month until that day.
		if (purchase.date().isAfter(today)) {
			throw new PurchaseConflictException(Reason.DATE_OUT_OF_RANGE);
		}
		AccountDay account = account(userId, purchase);
		requireCard(account, purchase.cardId());
		if (account.archived()) {
			throw new PurchaseConflictException(Reason.ACCOUNT_ARCHIVED);
		}
		if (account.periodNumber() == null) {
			throw new PurchaseConflictException(Reason.DATE_OUT_OF_RANGE);
		}
		if (transactions.countSince(userId, today.atStartOfDay(ZONE).toInstant()) >= MAX_PER_DAY) {
			throw new PurchaseConflictException(Reason.DAILY_LIMIT_REACHED);
		}
		Stored recorded = new Stored(UUID.randomUUID(), purchase);
		transactions.add(userId, requestId, recorded, now);
		return new Recorded(recorded, account.periodNumber(), true);
	}

	private AccountDay account(UUID userId, Purchase purchase) {
		return accounts.find(userId, purchase.accountId(), purchase.date()).orElseThrow(AccountNotFoundException::new);
	}

	private static void requireCard(AccountDay account, UUID cardId) {
		if (cardId == null && account.needsCard()) {
			throw new InvalidPurchaseException(InvalidPurchaseException.Reason.INVALID_DATA);
		}
		if (cardId != null && !account.cards().contains(cardId)) {
			throw new AccountNotFoundException();
		}
	}

}
