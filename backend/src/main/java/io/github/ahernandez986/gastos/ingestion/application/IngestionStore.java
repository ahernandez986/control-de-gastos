package io.github.ahernandez986.gastos.ingestion.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.ingestion.domain.NotificationText;
import io.github.ahernandez986.gastos.ingestion.domain.PurchaseNotice;
import io.github.ahernandez986.gastos.ingestion.domain.Reason;
import io.github.ahernandez986.gastos.ingestion.domain.Source;

/** The notifications of each user. Every change needs the user locked. */
public interface IngestionStore {

	/** Pending until someone reads it. */
	void add(UUID id, UUID userId, Source source, NotificationText text, Instant now);

	/** How many the user has stored from that moment on. */
	int countSince(UUID userId, Instant from);

	/**
	 * Whether another notification of the user is the same purchase: bank, card, authorization, amount and
	 * day. It says if that one was recorded, or is empty if there is none.
	 */
	Optional<Boolean> recordedBefore(UUID userId, UUID id, Source source, PurchaseNotice notice);

	/** Whether another notification with this text is waiting because nobody understood it. */
	boolean isWaitingUnknown(UUID userId, UUID id, Source source, NotificationText text);

	/** The copies of this text that were saved and never read, because the server stopped. */
	void deleteUnreadCopies(UUID userId, UUID id, Source source, NotificationText text);

	/**
	 * @param notice what was recognized, or null if nothing was
	 * @param keepMerchant false if it must not outlive the text
	 */
	void leavePending(UUID userId, UUID id, Reason reason, PurchaseNotice notice, boolean keepMerchant);

	void markRecorded(UUID userId, UUID id, PurchaseNotice notice, UUID transactionId);

	void delete(UUID userId, UUID id);

	/** Everything that this module keeps about the user. Without anything it does nothing. */
	void deleteAll(UUID userId);

	/**
	 * Deletes the resolved ones that are not after the limit, and takes the text and the authorization from
	 * the pending ones, without waiting for the rows that another transaction is using.
	 * @return how many rows changed, never more than the maximum
	 */
	int purge(Instant limit, int maximum);

}
