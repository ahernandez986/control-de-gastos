package io.github.ahernandez986.gastos.cards.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.cards.AccountCutoffs;
import io.github.ahernandez986.gastos.cards.CutoffRejectedException;
import io.github.ahernandez986.gastos.cards.CutoffRejectedException.Reason;
import io.github.ahernandez986.gastos.cards.domain.CreditAccount;
import io.github.ahernandez986.gastos.cards.domain.PeriodSchedule;
import io.github.ahernandez986.gastos.cards.domain.StatementPeriod;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
class ConfirmedCutoffs implements AccountCutoffs {

	private final CreditAccountStore accounts;

	private final Clock clock;

	ConfirmedCutoffs(CreditAccountStore accounts, Clock clock) {
		this.accounts = accounts;
		this.clock = clock;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public Optional<CutoffChange> change(UUID userId, UUID accountId, int version, int period, LocalDate cutoff,
			LocalDate today) {
		Optional<CreditAccount> found = accounts.find(userId, accountId);
		// Before calculating the period: a very distant one would go through every month until it.
		if (found.isEmpty() || period < 1 || period > openPeriod(found.get().schedule(), today)) {
			return Optional.empty();
		}
		CreditAccount account = found.get();
		if (account.version() != version) {
			throw new CutoffRejectedException(Reason.ACCOUNT_CHANGED);
		}
		PeriodSchedule before = account.schedule();
		if (period == openPeriod(before, today)) {
			throw new CutoffRejectedException(Reason.PERIOD_OPEN);
		}
		StatementPeriod current = before.period(period);
		// The statement arrives after the cutoff, so the period stays closed.
		if (cutoff != null && (cutoff.isBefore(current.start()) || !cutoff.isBefore(today))) {
			throw new CutoffRejectedException(Reason.OUT_OF_RANGE);
		}
		boolean same = cutoff == null ? !current.confirmed() : current.confirmed() && cutoff.equals(current.cutoff());
		if (same) {
			return Optional.of(new CutoffChange(AccountsOnADay.period(account, period, today),
					openPeriod(before, today), List.of()));
		}
		CreditAccount changed = account.withSchedule(changed(before, period, cutoff, today));
		accounts.update(userId, changed, clock.instant());
		return Optional.of(new CutoffChange(AccountsOnADay.period(changed, period, today),
				openPeriod(changed.schedule(), today),
				before.movedDays(changed.schedule(), today)
					.stream()
					.map(days -> new MovedDays(days.first(), days.last(), days.fromPeriod(), days.toPeriod()))
					.toList()));
	}

	private static PeriodSchedule changed(PeriodSchedule schedule, int period, LocalDate cutoff, LocalDate today) {
		try {
			return cutoff == null ? schedule.withoutConfirmedCutoff(period)
					: schedule.withConfirmedCutoff(period, cutoff, today);
		}
		catch (IllegalArgumentException ex) {
			throw new CutoffRejectedException(Reason.OUT_OF_RANGE);
		}
	}

	private static int openPeriod(PeriodSchedule schedule, LocalDate today) {
		return schedule.periodOf(today).number();
	}

}
