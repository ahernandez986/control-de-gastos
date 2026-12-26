package io.github.ahernandez986.gastos.cards;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Opens accounts of the demo with a period that has already closed, which nobody can do with a real
 * one. There is no route to it.
 */
public interface SampleAccounts {

	/** The caller has just created the user, inside its transaction. */
	Opened open(UUID userId, SampleAccount sample, LocalDate today, Instant now);

	/**
	 * @param bank as in the contract
	 * @param notificationEnding only in Banorte
	 * @param lastCutoff the day of the contract. The real one moves if banks close
	 * @param paymentDays null to pay the last cutoff on the next business day
	 * @param spendingLimit null for none
	 */
	record SampleAccount(String bank, String alias, String notificationEnding, LocalDate lastCutoff,
			Integer paymentDays, BigDecimal spendingLimit, List<SampleCard> cards) {
	}

	/** @param type as in the contract */
	record SampleCard(String ending, String type) {
	}

	/**
	 * @param cards in the same order
	 * @param lastCutoff the real one, which ends its first period
	 */
	record Opened(UUID id, List<UUID> cards, LocalDate lastCutoff) {
	}

}
