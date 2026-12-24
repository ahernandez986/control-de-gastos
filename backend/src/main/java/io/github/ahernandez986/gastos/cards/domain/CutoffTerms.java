package io.github.ahernandez986.gastos.cards.domain;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * When an account closes and is paid.
 *
 * @param day of the month; a shorter month uses its last day
 * @param paymentDays calendar days to pay
 */
public record CutoffTerms(int day, CutoffType type, int paymentDays) {

	private static final int MAX_PAYMENT_DAYS = 60;

	public CutoffTerms {
		Objects.requireNonNull(type);
		if (day < 1 || day > 31) {
			throw new IllegalArgumentException("The cutoff day must be between 1 and 31");
		}
		if (paymentDays < 1 || paymentDays > MAX_PAYMENT_DAYS) {
			throw new IllegalArgumentException("The days to pay must be between 1 and " + MAX_PAYMENT_DAYS);
		}
	}

	/** The cutoff day of the contract, before moving it to a business day. */
	LocalDate nominalCutoff(YearMonth month) {
		return month.atDay(Math.min(day, month.lengthOfMonth()));
	}

	/** It can fall in the previous or the next month. */
	LocalDate cutoff(YearMonth month, BusinessCalendar calendar) {
		LocalDate nominal = nominalCutoff(month);
		return switch (type) {
			case PREVIOUS_BUSINESS_DAY -> calendar.sameOrPrevious(nominal);
			case NEXT_BUSINESS_DAY -> calendar.sameOrNext(nominal);
		};
	}

	LocalDate paymentDue(YearMonth month, LocalDate realCutoff, BusinessCalendar calendar) {
		LocalDate from = switch (type) {
			case PREVIOUS_BUSINESS_DAY -> nominalCutoff(month);
			case NEXT_BUSINESS_DAY -> realCutoff;
		};
		return calendar.sameOrNext(from.plusDays(paymentDays));
	}

	/** The first month whose cutoff is that date or later. */
	YearMonth firstMonthClosingFrom(LocalDate date, BusinessCalendar calendar) {
		YearMonth month = YearMonth.from(date).minusMonths(1);
		while (cutoff(month, calendar).isBefore(date)) {
			month = month.plusMonths(1);
		}
		return month;
	}

	/** The month that a real cutoff belongs to. */
	YearMonth monthNearestTo(LocalDate realCutoff) {
		YearMonth month = YearMonth.from(realCutoff);
		return Stream.of(month, month.minusMonths(1), month.plusMonths(1))
			.min(Comparator.comparingLong(near -> Math.abs(ChronoUnit.DAYS.between(nominalCutoff(near), realCutoff))))
			.orElseThrow();
	}

}
