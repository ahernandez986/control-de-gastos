package io.github.ahernandez986.gastos.cards.application;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.cards.AccountOutlook;
import io.github.ahernandez986.gastos.cards.domain.CreditAccount;
import io.github.ahernandez986.gastos.cards.domain.StatementPeriod;
import org.springframework.stereotype.Component;

@Component
class AccountsToday implements AccountOutlook {

	private final CreditAccountStore accounts;

	AccountsToday(CreditAccountStore accounts) {
		this.accounts = accounts;
	}

	@Override
	public Optional<Outlook> find(UUID userId, UUID accountId, LocalDate today) {
		return accounts.find(userId, accountId).map(account -> on(account, today));
	}

	private static Outlook on(CreditAccount account, LocalDate today) {
		StatementPeriod open = account.schedule().periodOf(today);
		return new Outlook(period(open), open.nearCutoffFrom(),
				account.schedule().unpaidOn(today).stream().map(AccountsToday::period).toList(),
				account.spendingLimit(), new ScheduleCalendar(account.schedule()));
	}

	private static Period period(StatementPeriod period) {
		return new Period(period.number(), period.start(), period.cutoff(), period.paymentDue(), period.confirmed(),
				period.partial(), period.calendarKnown());
	}

}
