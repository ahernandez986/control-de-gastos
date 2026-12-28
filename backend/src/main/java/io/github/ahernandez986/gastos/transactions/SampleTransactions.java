package io.github.ahernandez986.gastos.transactions;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Records the purchases of a new demo, with their refunds, all at once. There is no route to it. */
public interface SampleTransactions {

	/**
	 * The caller has just created the user and their accounts, inside its transaction, and answers for
	 * the cards and the dates.
	 * @param purchases the last one is the last that the user recorded
	 */
	void record(UUID userId, List<SamplePurchase> purchases, Instant now);

	/**
	 * @param category as in the contract, or null for none
	 * @param installments the months, as in the contract, or null if it is a single payment
	 * @param refund null if nothing was returned
	 */
	record SamplePurchase(UUID accountId, UUID cardId, LocalDate date, BigDecimal amount, String merchant,
			String category, Integer installments, SampleRefund refund) {
	}

	/** To the card of its purchase. */
	record SampleRefund(LocalDate date, BigDecimal amount) {
	}

}
