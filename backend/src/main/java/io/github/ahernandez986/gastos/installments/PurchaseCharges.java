package io.github.ahernandez986.gastos.installments;

import java.math.BigDecimal;
import java.util.List;

/**
 * What a purchase in installments, and its refunds, add to each period. A refund counts whole in its own
 * period, and the installments go on. The one that completes the amount cancels the installments from its
 * period on, and credits only the difference, so that everything ends up in zero.
 *
 * @param firstPeriod the one of the first installment
 * @param refunds in the order of their periods
 */
public record PurchaseCharges(InstallmentPlan plan, int firstPeriod, List<Refund> refunds) {

	private static final BigDecimal NOTHING = new BigDecimal("0.00");

	public record Refund(int period, BigDecimal amount) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Refund";
		}

	}

	public PurchaseCharges {
		refunds = List.copyOf(refunds);
	}

	/** The number of the installment of that period, or 0 if it has none. */
	public int numberIn(int period) {
		int number = period - firstPeriod + 1;
		return number >= 1 && number < end() ? number : 0;
	}

	/** The installment of that period, or zero if it has none. */
	public BigDecimal chargedIn(int period) {
		int number = numberIn(period);
		return number == 0 ? NOTHING : plan.installment(number);
	}

	/** What that refund subtracts in its period. Negative if the earlier ones already gave back more than was charged. */
	public BigDecimal creditOf(int refund) {
		BigDecimal amount = refunds.get(refund).amount();
		return complete() && refund == refunds.size() - 1 ? amount.subtract(plan.from(end())) : amount;
	}

	/** How many installments there are until that period, included. */
	public int chargedUntil(int period) {
		return Math.clamp(period - firstPeriod + 1L, 0, end() - 1);
	}

	/** What the installments after that period add up to. */
	public BigDecimal pendingAfter(int period) {
		return plan.from(chargedUntil(period) + 1).subtract(plan.from(end()));
	}

	/** How many installments the refunds cancelled. */
	public int cancelled() {
		return plan.months() - end() + 1;
	}

	/** The number of the first installment that is not charged. */
	private int end() {
		int last = plan.months() + 1;
		return complete() ? Math.clamp(refunds.getLast().period() - firstPeriod + 1L, 1, last) : last;
	}

	private boolean complete() {
		return refunds.stream().map(Refund::amount).reduce(plan.amount(), BigDecimal::subtract).signum() <= 0;
	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "PurchaseCharges";
	}

}
