package io.github.ahernandez986.gastos.cards.application;

import java.time.LocalDate;

import io.github.ahernandez986.gastos.cards.AccountCalendar;
import io.github.ahernandez986.gastos.cards.domain.PeriodSchedule;

record ScheduleCalendar(PeriodSchedule schedule) implements AccountCalendar {

	@Override
	public int periodOf(LocalDate day) {
		return schedule.periodOf(day).number();
	}

	@Override
	public LocalDate cutoffOf(int period) {
		return schedule.period(period).cutoff();
	}

}
