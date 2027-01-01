package io.github.ahernandez986.gastos.ingestion.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.ingestion.application.PendingNotifications.Pending;
import io.github.ahernandez986.gastos.ingestion.domain.NotificationText;
import io.github.ahernandez986.gastos.ingestion.domain.PurchaseNotice;
import io.github.ahernandez986.gastos.ingestion.domain.Reason;
import io.github.ahernandez986.gastos.ingestion.domain.Source;
import io.github.ahernandez986.gastos.ingestion.domain.Status;

/** The notifications of each user. Every change needs the user locked. */
public interface IngestionStore {

	/** Pending until someone reads it. */
	void add(UUID id, UUID userId, Source source, NotificationText text, Instant now);

	/** How many the user has stored from that moment on. */
	int countSince(UUID userId, Instant from);

	/**
	 * Whether another notification of the user is the same purchase: bank, card, authorization, amount and
	 * day. Without an authorization, also its merchant and its second. It says how that one is, or is empty if there is none.
	 */
	Optional<Status> samePurchase(UUID userId, UUID id, Source source, PurchaseNotice notice);

	/** How the bank wrote the merchant of each transaction that a purchase with that amount recorded. */
	Map<UUID, String> merchantsOf(UUID userId, Source source, BigDecimal amount);

	/** How the bank wrote the merchant of a notification. Empty if it was not recognized or not allowed. */
	Optional<String> merchantOf(UUID userId, UUID id);

	/** How another notification with exactly this text is, or empty if there is none that someone read or resolved. */
	Optional<Status> sameText(UUID userId, UUID id, Source source, NotificationText text);

	/** The copies of this text that were saved and never read, because the server stopped. */
	void deleteUnreadCopies(UUID userId, UUID id, Source source, NotificationText text);

	/**
	 * @param notice what was recognized, or null if nothing was
	 * @param keepMerchant false if it must not outlive the text
	 */
	void leavePending(UUID userId, UUID id, Reason reason, PurchaseNotice notice, boolean keepMerchant);

	void markRecorded(UUID userId, UUID id, PurchaseNotice notice, UUID transactionId);

	void delete(UUID userId, UUID id);

	/** Empty if the user has no such notification. */
	Optional<Status> statusOf(UUID userId, UUID id);

	/**
	 * The person decided, so it no longer waits. It keeps what the bank wrote, to recognize a resend.
	 * @param transactionId null if it was discarded
	 */
	void resolve(UUID userId, UUID id, Status status, UUID transactionId);

	/**
	 * What waits for the person.
	 * @param textsAfter when the oldest text that can still be shown arrived
	 */
	Pending pending(UUID userId, Instant textsAfter, int maximum);

	/** Everything that this module keeps about the user. Without anything it does nothing. */
	void deleteAll(UUID userId);

	/**
	 * Deletes the resolved ones that are not after the limit, and takes the text and the authorization from
	 * the pending ones, without waiting for the rows that another transaction is using.
	 * @return how many rows changed, never more than the maximum
	 */
	int purge(Instant limit, int maximum);

}
