package io.github.ahernandez986.gastos.transactions.application;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import io.github.ahernandez986.gastos.cards.AccountDays;
import io.github.ahernandez986.gastos.cards.AccountDays.AccountDay;
import io.github.ahernandez986.gastos.cards.AccountDays.AccountPeriod;
import io.github.ahernandez986.gastos.transactions.application.PurchaseConflictException.Reason;
import io.github.ahernandez986.gastos.transactions.domain.InvalidPurchaseException;
import io.github.ahernandez986.gastos.transactions.domain.Purchase;
import org.springframework.stereotype.Component;

/** What an account asks of its purchases, when they are recorded and when they are edited. */
@Component
class PurchaseRules {

	static final ZoneId ZONE = ZoneId.of("America/Mexico_City");

	private final AccountDays accounts;

	PurchaseRules(AccountDays accounts) {
		this.accounts = accounts;
	}

	/**
	 * @param allowArchived whether it was already in that account
	 * @return the number of the period that it counts in
	 * @throws AccountNotFoundException if the account or the card is not of the user
	 * @throws PurchaseConflictException if that account does not take it
	 */
	int check(UUID userId, Purchase purchase, LocalDate today, boolean allowArchived) {
		// Before looking for its period, which goes through every month until that day.
		if (purchase.date().isAfter(today)) {
			throw new PurchaseConflictException(Reason.DATE_OUT_OF_RANGE);
		}
		AccountDay account = find(userId, purchase);
		requireCard(account, purchase.cardId());
		if (account.archived() && !allowArchived) {
			throw new PurchaseConflictException(Reason.ACCOUNT_ARCHIVED);
		}
		if (account.periodNumber() == null) {
			throw new PurchaseConflictException(Reason.DATE_OUT_OF_RANGE);
		}
		return account.periodNumber();
	}

	/** Of a purchase that is already stored. */
	int periodNumberOf(UUID userId, Purchase purchase) {
		return find(userId, purchase).periodNumber();
	}

	/** Of a purchase that is already stored. */
	AccountPeriod periodOf(UUID userId, Purchase purchase, LocalDate today) {
		return accounts.findPeriod(userId, purchase.accountId(), periodNumberOf(userId, purchase), today)
			.orElseThrow(AccountNotFoundException::new);
	}

	private AccountDay find(UUID userId, Purchase purchase) {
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
