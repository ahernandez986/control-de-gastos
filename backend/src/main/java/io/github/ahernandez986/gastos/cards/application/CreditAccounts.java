package io.github.ahernandez986.gastos.cards.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.CurrentSessions;
import io.github.ahernandez986.gastos.cards.TransactionHistory.LastUse;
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

	private final CurrentAccounts current;

	private final BusinessCalendar calendar;

	private final Clock clock;

	CreditAccounts(CurrentSessions sessions, CreditAccountStore accounts, CurrentAccounts current,
			BusinessCalendar calendar, Clock clock) {
		this.sessions = sessions;
		this.accounts = accounts;
		this.current = current;
		this.calendar = calendar;
		this.clock = clock;
	}

	/**
	 * An account with the period that is open today.
	 * @param spent the total of that period
	 * @param used the accounts and the cards of the user that have transactions
	 */
	public record Current(CreditAccount account, StatementPeriod period, BigDecimal spent, Set<UUID> used) {

		/** @param id of this account or of one of its cards */
		public boolean hasTransactions(UUID id) {
			return used.contains(id);
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Current";
		}

	}

	/** @param lastUse null if the user has no transactions */
	public record Overview(LocalDate today, LastUse lastUse, List<Current> accounts) {
	}

	/** @param created false if the same request had already created it */
	public record Creation(Current current, boolean created) {
	}

	/** @param earliestStart the first day of the period, when the account can start */
	public record Preview(LocalDate today, LocalDate earliestStart, StatementPeriod period) {
	}

	/** Several queries that must see the same data, also while another device creates an account. */
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public Overview list(UUID userId, UUID sessionId) {
		sessions.requireOpen(userId, sessionId);
		return current.of(userId, accounts.findAll(userId), today());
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
			return new Creation(current.of(userId, existing.get(), today), false);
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
		return new Creation(CurrentAccounts.ofNew(account, today), true);
	}

	private LocalDate today() {
		return today(clock);
	}

	static LocalDate today(Clock clock) {
		return LocalDate.ofInstant(clock.instant(), ZONE);
	}

}
