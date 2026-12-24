package io.github.ahernandez986.gastos.cards.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

import io.github.ahernandez986.gastos.auth.CurrentSessions;
import io.github.ahernandez986.gastos.cards.TransactionHistory;
import io.github.ahernandez986.gastos.cards.application.AccountConflictException.Reason;
import io.github.ahernandez986.gastos.cards.application.CreditAccounts.Current;
import io.github.ahernandez986.gastos.cards.domain.Alias;
import io.github.ahernandez986.gastos.cards.domain.CreditAccount;
import io.github.ahernandez986.gastos.cards.domain.CreditAccount.Card;
import io.github.ahernandez986.gastos.cards.domain.CutoffTerms;
import io.github.ahernandez986.gastos.cards.domain.NewCard;
import io.github.ahernandez986.gastos.cards.domain.StatementPeriod;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Changes of the accounts of the authenticated user. Each one says which version the person saw, and
 * the lock of the user makes the others wait, so two changes never overwrite each other. An account
 * or a card of another user is the same as one that does not exist.
 */
@Service
public class AccountChanges {

	private final CurrentSessions sessions;

	private final CreditAccountStore accounts;

	private final TransactionHistory history;

	private final CurrentAccounts current;

	private final Clock clock;

	AccountChanges(CurrentSessions sessions, CreditAccountStore accounts, TransactionHistory history,
			CurrentAccounts current, Clock clock) {
		this.sessions = sessions;
		this.accounts = accounts;
		this.history = history;
		this.current = current;
		this.clock = clock;
	}

	/** Who asks for a change, of which account, and the version that they saw. */
	public record Target(UUID userId, UUID sessionId, UUID accountId, int version) {
	}

	/** Terms of an account. The type of the cutoff comes from the bank, which never changes. */
	public record NewTerms(int cutoffDay, int paymentDays) {

		private CutoffTerms of(CreditAccount account) {
			return new CutoffTerms(cutoffDay, account.bank().cutoffType(), paymentDays);
		}

	}

	/** Stores nothing. */
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public StatementPeriod preview(UUID userId, UUID sessionId, UUID accountId, NewTerms terms) {
		sessions.requireOpen(userId, sessionId);
		CreditAccount account = accounts.find(userId, accountId).orElseThrow(AccountNotFoundException::new);
		LocalDate today = CreditAccounts.today(clock);
		return account.scheduleWith(terms.of(account), today).periodOf(today);
	}

	@Transactional
	public Current edit(Target target, Alias alias, String notificationEnding, BigDecimal spendingLimit,
			NewTerms terms) {
		return change(target, account -> account.withDetails(alias, notificationEnding, spendingLimit,
				terms.of(account), CreditAccounts.today(clock)));
	}

	@Transactional
	public Current archive(Target target, boolean archived) {
		return change(target, account -> account.withArchived(archived));
	}

	/** Its rules and its cards go with it. */
	@Transactional
	public void delete(Target target) {
		CreditAccount account = lock(target);
		requireNoTransactions(target, account.id());
		accounts.delete(target.userId(), account.id());
	}

	/** @param replaced the card that this one replaces, or null */
	@Transactional
	public Current addCard(Target target, NewCard request, UUID replaced) {
		return change(target, account -> {
			if (replaced != null) {
				card(account, replaced);
			}
			return account.withCard(
					new Card(UUID.randomUUID(), request.ending(), request.type(), request.alias(), true), replaced);
		});
	}

	/** The transactions keep the ending that they had, so then it must be another card. */
	@Transactional
	public Current editCard(Target target, UUID cardId, NewCard request, boolean active) {
		return change(target, account -> {
			if (!card(account, cardId).ending().equals(request.ending())) {
				requireNoTransactions(target, cardId);
			}
			return account
				.withChangedCard(new Card(cardId, request.ending(), request.type(), request.alias(), active));
		});
	}

	@Transactional
	public Current deleteCard(Target target, UUID cardId) {
		return change(target, account -> {
			card(account, cardId);
			requireNoTransactions(target, cardId);
			return account.withoutCard(cardId);
		});
	}

	private Current change(Target target, UnaryOperator<CreditAccount> change) {
		CreditAccount changed = change.apply(lock(target));
		accounts.update(target.userId(), changed, clock.instant());
		return current.of(target.userId(), changed, CreditAccounts.today(clock));
	}

	private CreditAccount lock(Target target) {
		sessions.requireOpenAndLockUser(target.userId(), target.sessionId());
		CreditAccount account = accounts.find(target.userId(), target.accountId())
			.orElseThrow(AccountNotFoundException::new);
		if (account.version() != target.version()) {
			throw new AccountConflictException(Reason.CHANGED);
		}
		return account;
	}

	private void requireNoTransactions(Target target, UUID accountOrCard) {
		Set<UUID> used = history.accountsAndCardsOf(target.userId());
		if (used.contains(accountOrCard)) {
			throw new AccountConflictException(Reason.HAS_TRANSACTIONS);
		}
	}

	private static Card card(CreditAccount account, UUID cardId) {
		return account.cards()
			.stream()
			.filter(card -> card.id().equals(cardId))
			.findFirst()
			.orElseThrow(AccountNotFoundException::new);
	}

}
