package io.github.ahernandez986.gastos.transactions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Records what the person completed by hand from a notification, with the same rules as any other movement. */
public interface CompletedMovements {

	/**
	 * Needs the transaction of the caller, who has already locked the user. A rejection changes nothing.
	 * @param requestId the same one never records two movements
	 * @param bankMerchant how the bank wrote the merchant, or null if it is not known. The next purchases that
	 * arrive with that name take the category that the person chose here
	 */
	Outcome record(UUID userId, UUID requestId, CompletedMovement movement, String bankMerchant);

	/** Whether that request recorded exactly this, and it is still like that. */
	boolean isRecorded(UUID userId, UUID requestId, CompletedMovement movement);

	/**
	 * @param type as in the contract, or null for a purchase
	 * @param cardId null if they did not say it, which only some accounts allow
	 * @param category as in the contract, or null for none
	 */
	record CompletedMovement(String type, UUID accountId, UUID cardId, LocalDate date, BigDecimal amount,
			String merchant, String category) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "CompletedMovement";
		}

	}

	/** One of them is null. */
	record Outcome(UUID transactionId, Rejection rejection) {
	}

	enum Rejection {

		INVALID_DATA, MERCHANT_NOT_ALLOWED,

		/** The account or the card is not of the user. */
		UNKNOWN_ACCOUNT,

		DATE_OUT_OF_RANGE, ACCOUNT_ARCHIVED, DAILY_LIMIT_REACHED, DEMO_LIMIT_REACHED,

		/** That request recorded another one. */
		ALREADY_RECORDED

	}

}
