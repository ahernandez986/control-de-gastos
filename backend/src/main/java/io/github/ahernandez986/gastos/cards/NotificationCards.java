package io.github.ahernandez986.gastos.cards;

import java.util.List;
import java.util.UUID;

/** Whose card a bank notification talks about. The caller has already locked the user. */
public interface NotificationCards {

	/** The cards of the user in Banamex with that ending, in any of their accounts, also the archived ones. */
	List<RegisteredCard> withBanamexEnding(UUID userId, String ending);

	/** @param active false if it was replaced or is no longer used */
	record RegisteredCard(UUID accountId, UUID cardId, boolean active, boolean archived) {
	}

}
