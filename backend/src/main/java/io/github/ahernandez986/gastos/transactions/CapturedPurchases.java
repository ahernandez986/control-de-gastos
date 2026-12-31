package io.github.ahernandez986.gastos.transactions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Records the purchases that arrive without the person, with the same rules as the ones made by hand. */
public interface CapturedPurchases {

	/**
	 * Needs the transaction of the caller, who has already locked the user. A rejection changes nothing, and
	 * that transaction can go on.
	 * @param requestId the same one never records two purchases
	 */
	Outcome record(UUID userId, UUID requestId, CapturedPurchase purchase);

	/**
	 * Whether that text can be the merchant of a movement. Nobody else should keep one that cannot: it could
	 * be the number of a card.
	 */
	boolean accepts(String merchant);

	/** Without a category, because nobody chose one. */
	record CapturedPurchase(UUID accountId, UUID cardId, LocalDate date, BigDecimal amount, String merchant) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "CapturedPurchase";
		}

	}

	/** One of them is null. */
	record Outcome(UUID transactionId, Rejection rejection) {
	}

	enum Rejection {

		INVALID_DATA, DATE_OUT_OF_RANGE, ACCOUNT_ARCHIVED, DAILY_LIMIT_REACHED

	}

}
