package io.github.ahernandez986.gastos.transactions.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * How much of the spending limit of an account its open period has used.
 *
 * @param percent rounded down, and zero with a balance in favor
 * @param difference what is left, or what was spent above the limit
 */
public record LimitUse(BigDecimal limit, long percent, BigDecimal difference, State state) {

	private static final BigDecimal HUNDRED = new BigDecimal(100);

	private static final BigDecimal NEAR_PERCENT = new BigDecimal(80);

	public enum State {

		UNDER, NEAR, REACHED, EXCEEDED

	}

	/** @param spent negative if the refunds exceed the purchases, which leaves more than the limit */
	public static LimitUse of(BigDecimal spent, BigDecimal limit) {
		// Without dividing, so that 79.999 percent is not 80.
		BigDecimal hundredfold = spent.multiply(HUNDRED);
		long percent = hundredfold.divide(limit, 0, RoundingMode.DOWN).max(BigDecimal.ZERO).longValueExact();
		return new LimitUse(limit, percent, limit.subtract(spent).abs(), stateOf(spent, hundredfold, limit));
	}

	private static State stateOf(BigDecimal spent, BigDecimal hundredfold, BigDecimal limit) {
		int compared = spent.compareTo(limit);
		if (compared > 0) {
			return State.EXCEEDED;
		}
		if (compared == 0) {
			return State.REACHED;
		}
		return hundredfold.compareTo(limit.multiply(NEAR_PERCENT)) >= 0 ? State.NEAR : State.UNDER;
	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "LimitUse";
	}

}
