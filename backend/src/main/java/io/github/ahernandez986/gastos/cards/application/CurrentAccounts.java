package io.github.ahernandez986.gastos.cards.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.github.ahernandez986.gastos.cards.TransactionHistory;
import io.github.ahernandez986.gastos.cards.TransactionHistory.Activity;
import io.github.ahernandez986.gastos.cards.TransactionHistory.Days;
import io.github.ahernandez986.gastos.cards.application.CreditAccounts.Current;
import io.github.ahernandez986.gastos.cards.application.CreditAccounts.Overview;
import io.github.ahernandez986.gastos.cards.domain.CreditAccount;
import io.github.ahernandez986.gastos.cards.domain.StatementPeriod;
import org.springframework.stereotype.Component;

/** Joins the accounts with what was spent in the period that is open today. */
@Component
class CurrentAccounts {

	private static final BigDecimal NOTHING = new BigDecimal("0.00");

	private final TransactionHistory history;

	CurrentAccounts(TransactionHistory history) {
		this.history = history;
	}

	Overview of(UUID userId, List<CreditAccount> accounts, LocalDate today) {
		List<Days> days = accounts.stream().map(account -> {
			StatementPeriod period = account.schedule().periodOf(today);
			return new Days(account.id(), period.number(), period.start(), period.cutoff(),
					new ScheduleCalendar(account.schedule()));
		}).toList();
		Activity activity = history.activityOf(userId, days);
		return new Overview(today, activity.last(),
				accounts.stream().map(account -> current(account, today, activity)).toList());
	}

	Current of(UUID userId, CreditAccount account, LocalDate today) {
		return of(userId, List.of(account), today).accounts().getFirst();
	}

	/** Without asking for its transactions, which it cannot have yet. */
	static Current ofNew(CreditAccount account, LocalDate today) {
		return current(account, today, Activity.NONE);
	}

	private static Current current(CreditAccount account, LocalDate today, Activity activity) {
		return new Current(account, account.schedule().periodOf(today),
				activity.spent().getOrDefault(account.id(), NOTHING), activity.used());
	}

}
