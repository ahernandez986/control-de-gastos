package io.github.ahernandez986.gastos.transactions.domain;

/** Says which rule was broken, and never the value, which could be the number of a card. */
public class InvalidMovementException extends RuntimeException {

	public enum Reason {

		INVALID_DATA, MERCHANT_NOT_ALLOWED

	}

	private final Reason reason;

	public InvalidMovementException(Reason reason) {
		super(reason.name());
		this.reason = reason;
	}

	public Reason reason() {
		return reason;
	}

	public static void require(boolean valid) {
		if (!valid) {
			throw new InvalidMovementException(Reason.INVALID_DATA);
		}
	}

}
