package io.github.ahernandez986.gastos.cards.domain;

/** Says which rule was broken, and never the value, which could be the number of a card. */
public class InvalidAccountException extends RuntimeException {

	public enum Reason {

		INVALID_DATA, ALIAS_NOT_ALLOWED, START_OUT_OF_RANGE, ENDING_TAKEN, CARD_LIMIT_REACHED, LAST_ACTIVE_CARD

	}

	private final Reason reason;

	public InvalidAccountException(Reason reason) {
		super(reason.name());
		this.reason = reason;
	}

	public Reason reason() {
		return reason;
	}

	static void require(boolean valid) {
		if (!valid) {
			throw new InvalidAccountException(Reason.INVALID_DATA);
		}
	}

}
