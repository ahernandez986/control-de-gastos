package io.github.ahernandez986.gastos.cards.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.CurrentSessions;
import io.github.ahernandez986.gastos.cards.TransactionHistory;
import io.github.ahernandez986.gastos.cards.application.AccountConflictException.Reason;
import io.github.ahernandez986.gastos.cards.domain.BusinessCalendar;
import io.github.ahernandez986.gastos.cards.domain.CreditAccount;
import io.github.ahernandez986.gastos.cards.domain.CutoffTerms;
import io.github.ahernandez986.gastos.cards.domain.InvalidAccountException;
import io.github.ahernandez986.gastos.cards.domain.NewAccount;
import io.github.ahernandez986.gastos.cards.domain.PeriodSchedule;
import io.github.ahernandez986.gastos.cards.domain.StatementPeriod;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** The credit accounts of the authenticated user. Every date is the one of Mexico City. */
@Service
public class CreditAccounts {

	private static final ZoneId ZONE = ZoneId.of("America/Mexico_City");

	private static final int MAX_ACCOUNTS = 10;

	private final CurrentSessions sessions;

	private final CreditAccountStore accounts;

	private final TransactionHistory history;

	private final BusinessCalendar calendar;

	private final Clock clock;

	CreditAccounts(CurrentSessions sessions, CreditAccountStore accounts, TransactionHistory history,
			BusinessCalendar calendar, Clock clock) {
		this.sessions = sessions;
		this.accounts = accounts;
		this.history = history;
		this.calendar = calendar;
		this.clock = clock;
	}

	/**
	 * An account with the period that is open today.
	 * @param used the accounts and the cards of the user that have transactions
	 */
	public record Current(CreditAccount account, StatementPeriod period, Set<UUID> used) {

		static Current of(CreditAccount account, LocalDate today, Set<UUID> used) {
			return new Current(account, account.schedule().periodOf(today), used);
		}

		/** @param id of this account or of one of its cards */
		public boolean hasTransactions(UUID id) {
			return used.contains(id);
		}

	}

	/** @param created false if the same request had already created it */
	public record Creation(Current current, boolean created) {
	}

	/** @param earliestStart the first day of the period, when the account can start */
	public record Preview(LocalDate today, LocalDate earliestStart, StatementPeriod period) {
	}

	/** Several queries that must see the same data, also while another device creates an account. */
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public List<Current> list(UUID userId, UUID sessionId) {
		sessions.requireOpen(userId, sessionId);
		LocalDate today = today();
		Set<UUID> used = history.accountsAndCardsOf(userId);
		return accounts.findAll(userId).stream().map(account -> Current.of(account, today, used)).toList();
	}

	/** Stores nothing and does not use the database. */
	public Preview preview(CutoffTerms terms) {
		LocalDate today = today();
		LocalDate earliestStart = PeriodSchedule.earliestStart(terms, today, calendar);
		return new Preview(today, earliestStart,
				PeriodSchedule.open(earliestStart, terms, today, calendar).periodOf(today));
	}

	/**
	 * The lock of the user makes simultaneous requests wait, so the same one never creates two
	 * accounts and nobody passes the maximum.
	 * @throws AccountConflictException if the request created another account, or there are too many
	 * @throws InvalidAccountException if the start is not in the current period
	 */
	@Transactional
	public Creation create(UUID userId, UUID sessionId, UUID requestId, NewAccount request) {
		sessions.requireOpenAndLockUser(userId, sessionId);
		LocalDate today = today();
		// Before the other checks: a retry can arrive when its start date is no longer valid.
		Optional<CreditAccount> existing = accounts.findByRequest(userId, requestId);
		if (existing.isPresent()) {
			if (!existing.get().comesFrom(request)) {
				throw new AccountConflictException(Reason.ALREADY_CREATED);
			}
			return new Creation(Current.of(existing.get(), today, history.accountsAndCardsOf(userId)), false);
		}
		if (accounts.count(userId) >= MAX_ACCOUNTS) {
			throw new AccountConflictException(Reason.LIMIT_REACHED);
		}
		if (request.startsOn().isAfter(today)
				|| request.startsOn().isBefore(PeriodSchedule.earliestStart(request.terms(), today, calendar))) {
			throw new InvalidAccountException(InvalidAccountException.Reason.START_OUT_OF_RANGE);
		}
		CreditAccount account = CreditAccount.open(request, today, calendar);
		accounts.add(userId, requestId, account, clock.instant());
		return new Creation(Current.of(account, today, Set.of()), true);
	}

	private LocalDate today() {
		return today(clock);
	}

	static LocalDate today(Clock clock) {
		return LocalDate.ofInstant(clock.instant(), ZONE);
	}

}
