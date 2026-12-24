package io.github.ahernandez986.gastos.cards;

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

}
