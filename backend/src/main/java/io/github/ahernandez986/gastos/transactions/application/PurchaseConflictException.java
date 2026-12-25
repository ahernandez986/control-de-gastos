package io.github.ahernandez986.gastos.transactions.application;

/** The purchase is valid, but it cannot be recorded or edited like that now. */
public class PurchaseConflictException extends RuntimeException {

	public enum Reason {

		ALREADY_CREATED, CHANGED, DATE_OUT_OF_RANGE, ACCOUNT_ARCHIVED, DAILY_LIMIT_REACHED, DAILY_EDIT_LIMIT_REACHED

	}

	private final Reason reason;

	public PurchaseConflictException(Reason reason) {
		super(reason.name());
		this.reason = reason;
	}

	public Reason reason() {
		return reason;
	}

}
