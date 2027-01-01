package io.github.ahernandez986.gastos.ingestion.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A purchase that a bank notified, or its cancellation.
 *
 * @param ending of the card, or of the account in Banorte
 * @param merchant without the padding and the city of the bank
 * @param operatedAt in Mexico City, as the bank wrote it, or null if the text was cut
 * @param authorization as text, because it can start with zero. Null if the bank does not say it
 * @param possibleWithdrawal whether it could be cash instead of a purchase
 */
public record PurchaseNotice(Type type, String ending, String merchant, BigDecimal amount, LocalDateTime operatedAt,
		String authorization, boolean possibleWithdrawal) {

	public enum Type {

		PURCHASE, CANCELLATION

	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "PurchaseNotice";
	}

}
