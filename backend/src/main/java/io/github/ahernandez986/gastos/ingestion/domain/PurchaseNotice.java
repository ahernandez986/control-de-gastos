package io.github.ahernandez986.gastos.ingestion.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A purchase that a bank notified.
 *
 * @param ending of the card
 * @param merchant without the padding and the city of the bank
 * @param operatedAt in Mexico City, as the bank wrote it
 * @param authorization as text, because it can start with zero
 * @param possibleWithdrawal whether it could be cash instead of a purchase
 */
public record PurchaseNotice(String ending, String merchant, BigDecimal amount, LocalDateTime operatedAt,
		String authorization, boolean possibleWithdrawal) {

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "PurchaseNotice";
	}

}
