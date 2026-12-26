package io.github.ahernandez986.gastos.cards.application;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import io.github.ahernandez986.gastos.cards.SampleAccounts;
import io.github.ahernandez986.gastos.cards.domain.Alias;
import io.github.ahernandez986.gastos.cards.domain.Bank;
import io.github.ahernandez986.gastos.cards.domain.BusinessCalendar;
import io.github.ahernandez986.gastos.cards.domain.CardType;
import io.github.ahernandez986.gastos.cards.domain.CreditAccount;
import io.github.ahernandez986.gastos.cards.domain.CutoffTerms;
import io.github.ahernandez986.gastos.cards.domain.CutoffType;
import io.github.ahernandez986.gastos.cards.domain.NewAccount;
import io.github.ahernandez986.gastos.cards.domain.NewCard;
import io.github.ahernandez986.gastos.cards.domain.PeriodSchedule;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
class AccountsOfTheDemo implements SampleAccounts {

	private final CreditAccountStore accounts;

	private final BusinessCalendar calendar;

	AccountsOfTheDemo(CreditAccountStore accounts, BusinessCalendar calendar) {
		this.accounts = accounts;
		this.calendar = calendar;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public Opened open(UUID userId, SampleAccount sample, LocalDate today, Instant now) {
		Bank bank = Bank.valueOf(sample.bank());
		LocalDate lastCutoff = bank.cutoffType() == CutoffType.PREVIOUS_BUSINESS_DAY
				? calendar.sameOrPrevious(sample.lastCutoff()) : calendar.sameOrNext(sample.lastCutoff());
		CutoffTerms terms = new CutoffTerms(sample.lastCutoff().getDayOfMonth(), bank.cutoffType(),
				sample.paymentDays() == null ? daysToPayAfter(today, lastCutoff) : sample.paymentDays());
		// As if it had been created on the first day of the period that has just closed.
		LocalDate start = PeriodSchedule.earliestStart(terms, lastCutoff, calendar);
		CreditAccount account = CreditAccount.open(new NewAccount(bank, new Alias(sample.alias()),
				sample.notificationEnding(), terms, sample.spendingLimit(), start,
				sample.cards().stream().map(card -> new NewCard(card.ending(), CardType.valueOf(card.type()), null)).toList()),
				start, calendar);
		accounts.add(userId, UUID.randomUUID(), account, now);
		return new Opened(account.id(), account.cards().stream().map(CreditAccount.Card::id).toList(), lastCutoff);
	}

	private int daysToPayAfter(LocalDate today, LocalDate cutoff) {
		return (int) ChronoUnit.DAYS.between(cutoff, calendar.sameOrNext(today.plusDays(1)));
	}

}
