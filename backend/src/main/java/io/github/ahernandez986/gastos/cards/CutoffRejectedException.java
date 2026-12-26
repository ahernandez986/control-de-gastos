package io.github.ahernandez986.gastos.cards;

/** The cutoff of a period cannot change like that now. */
public class CutoffRejectedException extends RuntimeException {

	public enum Reason {

		ACCOUNT_CHANGED, PERIOD_OPEN, OUT_OF_RANGE

	}

	private final Reason reason;

	public CutoffRejectedException(Reason reason) {
		super(reason.name());
		this.reason = reason;
	}

	public Reason reason() {
		return reason;
	}

}
