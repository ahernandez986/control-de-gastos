package io.github.ahernandez986.gastos.transactions.domain;

import java.util.UUID;

/**
 * Whether a movement adds or subtracts. It never changes: whoever is wrong deletes it and records another.
 *
 * @param purchaseId the purchase that a refund belongs to, or null if nobody said which one
 */
public record Kind(Type type, UUID purchaseId) {

	public enum Type {

		PURCHASE, REFUND

	}

	public static final Kind PURCHASE = new Kind(Type.PURCHASE, null);

	public Kind {
		InvalidMovementException.require(type != null && (type == Type.REFUND || purchaseId == null));
	}

	/** Whether it is a refund with its purchase. */
	public boolean linked() {
		return purchaseId != null;
	}

	/** A refund with a purchase uses the category of that purchase, so it has none of its own. */
	public void check(Movement movement) {
		InvalidMovementException.require(!linked() || movement.category() == null);
	}

}
