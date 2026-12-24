package io.github.ahernandez986.gastos.cards.application;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import io.github.ahernandez986.gastos.cards.AccountDays;
import io.github.ahernandez986.gastos.cards.domain.Bank;
import io.github.ahernandez986.gastos.cards.domain.CreditAccount;
import io.github.ahernandez986.gastos.cards.domain.PeriodSchedule;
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

	private static AccountDay on(CreditAccount account, LocalDate day) {
		PeriodSchedule schedule = account.schedule();
		return new AccountDay(account.archived(), account.bank() == Bank.BANAMEX,
				account.cards().stream().map(CreditAccount.Card::id).collect(Collectors.toUnmodifiableSet()),
				day.isBefore(schedule.startsOn()) ? null : schedule.periodOf(day).number());
	}

}
