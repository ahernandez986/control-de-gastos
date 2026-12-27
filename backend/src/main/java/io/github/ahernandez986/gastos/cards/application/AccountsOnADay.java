package io.github.ahernandez986.gastos.cards.application;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import io.github.ahernandez986.gastos.cards.AccountDays;
import io.github.ahernandez986.gastos.cards.domain.Bank;
import io.github.ahernandez986.gastos.cards.domain.CreditAccount;
import io.github.ahernandez986.gastos.cards.domain.PeriodSchedule;
import io.github.ahernandez986.gastos.cards.domain.StatementPeriod;
import org.springframework.stereotype.Component;

@Component
class AccountsOnADay implements AccountDays {

	private final CreditAccountStore accounts;

	AccountsOnADay(CreditAccountStore accounts) {
		this.accounts = accounts;
	}

	@Override
	public Optional<AccountDay> find(UUID userId, UUID accountId, LocalDate day) {
		return accounts.find(userId, accountId).map(account -> on(account, day));
	}

	@Override
	public Optional<AccountPeriod> findPeriod(UUID userId, UUID accountId, Integer number, LocalDate today) {
		return accounts.find(userId, accountId).flatMap(account -> {
			int open = account.schedule().periodOf(today).number();
			int wanted = number == null ? open : number;
			if (wanted < 1 || wanted > open) {
				return Optional.empty();
			}
			return Optional.of(period(account, wanted, today));
		});
	}

	static AccountPeriod period(CreditAccount account, int number, LocalDate today) {
		StatementPeriod period = account.schedule().period(number);
		return new AccountPeriod(number, period.start(), period.cutoff(), period.confirmed(), period.contains(today),
				cardsOf(account), new ScheduleCalendar(account.schedule()));
	}

	private static AccountDay on(CreditAccount account, LocalDate day) {
		PeriodSchedule schedule = account.schedule();
		StatementPeriod period = day.isBefore(schedule.startsOn()) ? null : schedule.periodOf(day);
		return new AccountDay(account.archived(), account.bank() == Bank.BANAMEX, cardsOf(account),
				period == null ? null : period.number(),
				period != null && period.confirmed() && period.isNearCutoff(day));
	}

	private static Set<UUID> cardsOf(CreditAccount account) {
		return account.cards().stream().map(CreditAccount.Card::id).collect(Collectors.toUnmodifiableSet());
	}

}
