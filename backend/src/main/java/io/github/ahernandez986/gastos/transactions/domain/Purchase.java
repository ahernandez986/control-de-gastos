package io.github.ahernandez986.gastos.transactions.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.UUID;

/**
 * What a person bought with an account.
 *
 * @param cardId null if they did not say it, which only some accounts allow
 * @param amount in pesos, always with 2 decimals
 * @param date in Mexico City
 * @param category null if nobody chose one
 */
public record Purchase(UUID accountId, UUID cardId, BigDecimal amount, Merchant merchant, LocalDate date,
		Category category) {

	private static final BigDecimal MIN = new BigDecimal("0.01");

	private static final BigDecimal MAX = new BigDecimal("9999999.99");

	public Purchase {
		InvalidPurchaseException.require(accountId != null && amount != null && merchant != null && date != null);
		InvalidPurchaseException
			.require(amount.scale() <= 2 && amount.compareTo(MIN) >= 0 && amount.compareTo(MAX) <= 0);
		// So that two equal amounts are always equal records.
		amount = amount.setScale(2, RoundingMode.UNNECESSARY);
	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "Purchase";
	}

}
