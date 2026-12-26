package io.github.ahernandez986.gastos.cards;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.cards.AccountDays.AccountPeriod;

/**
 * Changes the real cutoffs of an account. What was recorded in it belongs to another module, which starts
 * the change, so that both are stored together or not at all.
 */
public interface AccountCutoffs {

	/**
	 * The caller has already checked the session and locked the user, inside its transaction.
	 * @param version of the account that the person saw
	 * @param cutoff the one of the bank statement, or null to go back to the estimated one
	 * @return empty if the user has no such account, or it has no such period yet
	 * @throws CutoffRejectedException if that period cannot end on that day
	 */
	Optional<CutoffChange> change(UUID userId, UUID accountId, int version, int period, LocalDate cutoff,
			LocalDate today);

	/**
	 * @param period as it is now
	 * @param openPeriod the number of the one that is open today, after the change
	 * @param moved the days until today that are now in another period, in order
	 */
	record CutoffChange(AccountPeriod period, int openPeriod, List<MovedDays> moved) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "CutoffChange";
		}

	}

	/** Both ends are included. */
	record MovedDays(LocalDate first, LocalDate last, int fromPeriod, int toPeriod) {
	}

}
