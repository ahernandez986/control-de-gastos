package io.github.ahernandez986.gastos.cards;

import java.time.LocalDate;

/** The periods of one account, already read. Asking it never goes to the database. */
public interface AccountCalendar {

	/**
	 * The number of the period of that day.
	 * @param day from the start of the account to today
	 */
	int periodOf(LocalDate day);

	/** The last day of that period, also of the ones to come, which are estimated. */
	LocalDate cutoffOf(int period);

}
