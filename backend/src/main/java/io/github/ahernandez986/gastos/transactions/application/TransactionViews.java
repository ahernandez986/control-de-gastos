package io.github.ahernandez986.gastos.transactions.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.CurrentSessions;
import io.github.ahernandez986.gastos.cards.AccountDays;
import io.github.ahernandez986.gastos.cards.AccountDays.AccountPeriod;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Cursor;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Days;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Filter;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.PastChange;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Totals;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** What the authenticated user can read. Its several queries see the same data. */
@Service
public class TransactionViews {

	private static final int PAGE = 100;

	private final CurrentSessions sessions;

	private final AccountDays accounts;

	private final MovementRules rules;

	private final TransactionStore transactions;

	private final Clock clock;

	TransactionViews(CurrentSessions sessions, AccountDays accounts, MovementRules rules,
			TransactionStore transactions, Clock clock) {
		this.sessions = sessions;
		this.accounts = accounts;
		this.rules = rules;
		this.transactions = transactions;
		this.clock = clock;
	}

	/**
	 * @param period null for the open one
	 * @param after null for the first page
	 */
	public record Query(UUID accountId, Integer period, Filter filter, Cursor after) {
	}

	/** @param next null in the last page */
	public record Page(LocalDate today, AccountPeriod period, Totals totals, List<Stored> transactions, Cursor next) {
	}

	/** @param changes the newest first */
	public record Detail(Stored transaction, AccountPeriod period, List<PastChange> changes) {
	}

	/** @throws AccountNotFoundException if the account, the card or the period is not of the user */
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public Page list(UUID userId, UUID sessionId, Query query) {
		sessions.requireOpen(userId, sessionId);
		LocalDate today = today();
		AccountPeriod period = accounts.findPeriod(userId, query.accountId(), query.period(), today)
			.orElseThrow(AccountNotFoundException::new);
		UUID card = query.filter().cardId();
		if (card != null && !period.cards().contains(card)) {
			throw new AccountNotFoundException();
		}
		Days days = new Days(userId, query.accountId(), period.start(), period.cutoff());
		Totals totals = transactions.totals(days, query.filter());
		// One more than the page, to know whether there is another.
		List<Stored> found = transactions.list(days, query.filter(), query.after(), PAGE + 1);
		if (found.size() <= PAGE) {
			return new Page(today, period, totals, found, null);
		}
		Stored last = found.get(PAGE - 1);
		return new Page(today, period, totals, found.subList(0, PAGE),
				new Cursor(last.movement().date(), last.createdAt(), last.id()));
	}

	/** @throws TransactionNotFoundException if it is not of the user */
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public Detail find(UUID userId, UUID sessionId, UUID id) {
		sessions.requireOpen(userId, sessionId);
		Stored stored = transactions.find(userId, id).orElseThrow(TransactionNotFoundException::new);
		return new Detail(stored, rules.periodOf(userId, stored.movement(), today()), transactions.changesOf(userId, id));
	}

	private LocalDate today() {
		return LocalDate.ofInstant(clock.instant(), MovementRules.ZONE);
	}

}
