package io.github.ahernandez986.gastos.transactions.application;

/** The movement is valid, but it cannot be recorded or edited like that now. */
public class TransactionConflictException extends RuntimeException {

	public enum Reason {

		ALREADY_CREATED, CHANGED, DATE_OUT_OF_RANGE, ACCOUNT_ARCHIVED, DAILY_LIMIT_REACHED, DEMO_LIMIT_REACHED,
		DAILY_EDIT_LIMIT_REACHED, REFUND_EXCEEDS_PURCHASE, REFUND_BEFORE_PURCHASE, PURCHASE_HAS_REFUNDS, NOT_NEAR_CONFIRMED_CUTOFF,
		MOVED_TO_FUTURE_PERIOD, INSTALLMENTS_TOO_SMALL, PURCHASE_CANCELLED

	}

	private final Reason reason;

	public TransactionConflictException(Reason reason) {
		super(reason.name());
		this.reason = reason;
	}

	public Reason reason() {
		return reason;
	}

}
