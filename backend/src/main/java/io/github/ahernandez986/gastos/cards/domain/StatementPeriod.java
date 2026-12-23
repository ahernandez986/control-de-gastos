package io.github.ahernandez986.gastos.cards.domain;

import java.time.LocalDate;

/**
 * What an account spends between two cutoffs.
 *
 * @param number never changes, even if the dates do
 * @param start the day after the previous cutoff, or the first day of the account
 * @param cutoff the last day, included
 * @param nearCutoffFrom purchases from this day on may be charged after the cutoff
 * @param confirmed whether the cutoff comes from the bank statement; otherwise it is estimated
 * @param partial whether the account started when the period was already open
 * @param calendarKnown false if its dates can still change, because the holidays are not published
 */
public record StatementPeriod(int number, LocalDate start, LocalDate cutoff, LocalDate paymentDue,
		LocalDate nearCutoffFrom, boolean confirmed, boolean partial, boolean calendarKnown) {

	public boolean contains(LocalDate date) {
		return !date.isBefore(start) && !date.isAfter(cutoff);
	}

	public boolean isNearCutoff(LocalDate date) {
		return !date.isBefore(nearCutoffFrom) && !date.isAfter(cutoff);
	}

}
