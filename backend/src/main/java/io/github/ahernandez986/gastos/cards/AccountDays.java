package io.github.ahernandez986.gastos.cards;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** What the other modules need to know of an account to record something in it. */
public interface AccountDays {

	/**
	 * An account of the user on that day, or empty if they have none with that identifier. The caller
	 * has already checked the session, and locked the user if it is going to write. It also rejects the
	 * days in the future: a very distant one would take minutes.
	 */
	Optional<AccountDay> find(UUID userId, UUID accountId, LocalDate day);

	/**
	 * A period of an account of the user, or empty if they have no such account or the period is not
	 * between the first one and the one that is open today. The caller has already checked the session.
	 * @param number null for the open one
	 */
	Optional<AccountPeriod> findPeriod(UUID userId, UUID accountId, Integer number, LocalDate today);

	/**
	 * Both ends are included.
	 * @param confirmed whether the cutoff comes from the bank statement; otherwise it is estimated
	 * @param open whether today is in it
	 * @param cards of the account, also the inactive ones
	 * @param calendar every period of the account
	 */
	record AccountPeriod(int number, LocalDate start, LocalDate cutoff, boolean confirmed, boolean open,
			Set<UUID> cards, AccountCalendar calendar) {
	}

	/**
	 * @param needsCard whether everything recorded in it says its card
	 * @param cards also the inactive ones
	 * @param periodNumber the period of that day, or null if the account had not started
	 * @param nearConfirmedCutoff whether the bank may have charged it in the next period, once the person
	 * confirmed the cutoff of this one
	 */
	record AccountDay(boolean archived, boolean needsCard, Set<UUID> cards, Integer periodNumber,
			boolean nearConfirmedCutoff) {
	}

}
