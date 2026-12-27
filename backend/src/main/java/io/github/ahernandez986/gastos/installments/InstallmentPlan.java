package io.github.ahernandez986.gastos.installments;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * An amount split into equal months. Each installment is rounded to the nearest cent, and the last one
 * takes the difference, so they always add up to the amount.
 *
 * @param amount in pesos, with 2 decimals
 */
public record InstallmentPlan(BigDecimal amount, int months) {

	/** The ones that the owner decided. */
	public static final List<Integer> TERMS = List.of(3, 6, 9, 12, 18, 24);

	private static final BigDecimal CENT = new BigDecimal("0.01");

	private static final BigDecimal NOTHING = new BigDecimal("0.00");

	public InstallmentPlan {
		if (!isPossible(amount, months)) {
			throw new IllegalArgumentException("That amount cannot be paid in those months");
		}
	}

	/** Whether every installment has at least one cent. A small amount in many months would leave some without it. */
	public static boolean isPossible(BigDecimal amount, int months) {
		if (!TERMS.contains(months)) {
			return false;
		}
		BigDecimal regular = regular(amount, months);
		return regular.compareTo(CENT) >= 0 && last(amount, months).compareTo(CENT) >= 0;
	}

	/** Every installment but the last one. */
	public BigDecimal regular() {
		return regular(amount, months);
	}

	public BigDecimal last() {
		return last(amount, months);
	}

	/** @param number from 1 to the months */
	public BigDecimal installment(int number) {
		return from(number).subtract(from(number + 1));
	}

	/** What that installment and the ones after it add up to. All of them until the first one, and nothing after the last. */
	public BigDecimal from(int number) {
		if (number > months) {
			return NOTHING;
		}
		return amount.subtract(regular().multiply(BigDecimal.valueOf(Math.max(number, 1) - 1L)));
	}

	private static BigDecimal regular(BigDecimal amount, int months) {
		return amount.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
	}

	private static BigDecimal last(BigDecimal amount, int months) {
		return amount.subtract(regular(amount, months).multiply(BigDecimal.valueOf(months - 1L)));
	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "InstallmentPlan";
	}

}
