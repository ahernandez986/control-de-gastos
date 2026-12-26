package io.github.ahernandez986.gastos.transactions.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** A purchase and its refunds, which always have to match. */
public record PurchaseRefunds(Movement purchase, List<Movement> refunds) {

	public enum Mismatch {

		OTHER_ACCOUNT, BEFORE_PURCHASE, EXCEEDS_PURCHASE

	}

	/** The first rule that they break, or empty if they match. */
	public Optional<Mismatch> mismatch() {
		if (refunds.stream().anyMatch(refund -> !refund.accountId().equals(purchase.accountId()))) {
			return Optional.of(Mismatch.OTHER_ACCOUNT);
		}
		if (refunds.stream().anyMatch(refund -> refund.date().isBefore(purchase.date()))) {
			return Optional.of(Mismatch.BEFORE_PURCHASE);
		}
		return refundable().signum() < 0 ? Optional.of(Mismatch.EXCEEDS_PURCHASE) : Optional.empty();
	}

	/** What is left to refund. */
	public BigDecimal refundable() {
		return refunds.stream().map(Movement::amount).reduce(purchase.amount(), BigDecimal::subtract);
	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "PurchaseRefunds";
	}

}
