package io.github.ahernandez986.gastos.cards;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The periods of an account that matter today, and its limit. Another module knows what was spent in them. */
public interface AccountOutlook {

	/** Empty if the user has no such account. The caller has already checked the session. */
	Optional<Outlook> find(UUID userId, UUID accountId, LocalDate today);

	/**
	 * @param open the period of today
	 * @param nearCutoffFrom what was bought in the open period from this day on may be charged in the next one
	 * @param unpaid the closed periods whose payment date has not passed, the first one to pay first
	 * @param spendingLimit null if the person set none
	 * @param calendar every period of the account
	 */
	record Outlook(Period open, LocalDate nearCutoffFrom, List<Period> unpaid, BigDecimal spendingLimit,
			AccountCalendar calendar) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Outlook";
		}

	}

	/**
	 * Both ends are included.
	 * @param confirmed whether the cutoff comes from the bank statement; otherwise it is estimated
	 * @param partial whether the account started when the period was already open
	 * @param calendarKnown false if its dates can still change, because the holidays are not published
	 */
	record Period(int number, LocalDate start, LocalDate cutoff, LocalDate paymentDue, boolean confirmed,
			boolean partial, boolean calendarKnown) {
	}

}
