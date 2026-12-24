package io.github.ahernandez986.gastos.cards.application;

/** The data is valid, but not with what the user already has. */
public class AccountConflictException extends RuntimeException {

	public enum Reason {

		ALREADY_CREATED, LIMIT_REACHED, CHANGED, HAS_TRANSACTIONS

	}

	private final Reason reason;

	AccountConflictException(Reason reason) {
		super(reason.name());
		this.reason = reason;
	}

	public Reason reason() {
		return reason;
	}

}
