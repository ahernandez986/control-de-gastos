package io.github.ahernandez986.gastos.cards;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the module of the transactions tells this one, which cannot depend on it. An account or a card
 * with transactions is never deleted.
 */
public interface TransactionHistory {

	/**
	 * The accounts and the cards of the user that have a transaction, whatever its state. When it
	 * decides a deletion, the user is already locked, so a transaction recorded under the same lock
	 * cannot be missed.
	 */
	Set<UUID> accountsAndCardsOf(UUID userId);

	/** @param periods the period to add up in each account, at most one per account */
	Activity activityOf(UUID userId, List<Days> periods);

	/**
	 * Both ends are included.
	 * @param period its number, for what the person moved there or away
	 * @param calendar every period of the account, for the purchases in installments
	 */
	record Days(UUID accountId, int period, LocalDate first, LocalDate last, AccountCalendar calendar) {
	}

	/**
	 * @param used the same as {@link #accountsAndCardsOf}
	 * @param spent by account, without the ones that spent nothing in that period
	 * @param last null if the user has no transactions
	 */
	record Activity(Set<UUID> used, Map<UUID, BigDecimal> spent, LastUse last) {

		public static final Activity NONE = new Activity(Set.of(), Map.of(), null);

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Activity";
		}

	}

	/**
	 * Where the last transaction was recorded.
	 * @param cardId null if it has none
	 */
	record LastUse(UUID accountId, UUID cardId) {
	}

}
