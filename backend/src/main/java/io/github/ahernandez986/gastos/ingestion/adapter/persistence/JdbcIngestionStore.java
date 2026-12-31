package io.github.ahernandez986.gastos.ingestion.adapter.persistence;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.ingestion.application.IngestionStore;
import io.github.ahernandez986.gastos.ingestion.domain.NotificationText;
import io.github.ahernandez986.gastos.ingestion.domain.PurchaseNotice;
import io.github.ahernandez986.gastos.ingestion.domain.Reason;
import io.github.ahernandez986.gastos.ingestion.domain.Source;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

@Repository
class JdbcIngestionStore implements IngestionStore {

	private final JdbcClient jdbc;

	JdbcIngestionStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void add(UUID id, UUID userId, Source source, NotificationText text, Instant now) {
		jdbc.sql("""
				INSERT INTO ingestion_events (id, user_id, source, status, reason, text, created_at)
				VALUES (:id, :userId, :source, 'PENDING', :reason, :text, :now)
				""")
			.param("id", id)
			.param("userId", userId)
			.param("source", source.name())
			.param("reason", Reason.NOT_READ.name())
			.param("text", text.value())
			.param("now", now.atOffset(ZoneOffset.UTC))
			.update();
	}

	@Override
	public int countSince(UUID userId, Instant from) {
		return jdbc.sql("SELECT count(*) FROM ingestion_events WHERE user_id = :userId AND created_at >= :from")
			.param("userId", userId)
			.param("from", from.atOffset(ZoneOffset.UTC))
			.query(Integer.class)
			.single();
	}

	/** The index ingestion_events_same_purchase_idx has the same columns. */
	@Override
	public Optional<Boolean> recordedBefore(UUID userId, UUID id, Source source, PurchaseNotice notice) {
		return jdbc.sql("""
				SELECT status = 'RECORDED' FROM ingestion_events
				WHERE user_id = :userId AND id <> :id AND source = :source AND ending = :ending
				  AND bank_authorization = :authorization AND amount = :amount
				  AND CAST(operated_at AS DATE) = :day
				""")
			.param("userId", userId)
			.param("id", id)
			.param("source", source.name())
			.param("ending", notice.ending())
			.param("authorization", notice.authorization())
			.param("amount", notice.amount())
			.param("day", notice.operatedAt().toLocalDate())
			.query(Boolean.class)
			.optional();
	}

	@Override
	public boolean isWaitingUnknown(UUID userId, UUID id, Source source, NotificationText text) {
		return jdbc.sql("""
				SELECT EXISTS (SELECT 1 FROM ingestion_events
				WHERE user_id = :userId AND id <> :id AND source = :source AND reason = :reason AND text = :text)
				""")
			.param("userId", userId)
			.param("id", id)
			.param("source", source.name())
			.param("reason", Reason.UNKNOWN_TEXT.name())
			.param("text", text.value())
			.query(Boolean.class)
			.single();
	}

	@Override
	public void deleteUnreadCopies(UUID userId, UUID id, Source source, NotificationText text) {
		jdbc.sql("""
				DELETE FROM ingestion_events
				WHERE user_id = :userId AND id <> :id AND source = :source AND reason = :reason AND text = :text
				""")
			.param("userId", userId)
			.param("id", id)
			.param("source", source.name())
			.param("reason", Reason.NOT_READ.name())
			.param("text", text.value())
			.update();
	}

	@Override
	public void leavePending(UUID userId, UUID id, Reason reason, PurchaseNotice notice, boolean keepMerchant) {
		String merchant = keepMerchant ? notice.merchant() : null;
		update(userId, id, notice, merchant).param("status", "PENDING")
			.param("reason", reason.name())
			.param("transactionId", null)
			.update();
	}

	@Override
	public void markRecorded(UUID userId, UUID id, PurchaseNotice notice, UUID transactionId) {
		update(userId, id, notice, notice.merchant()).param("status", "RECORDED")
			.param("reason", null)
			.param("transactionId", transactionId)
			.update();
	}

	private StatementSpec update(UUID userId, UUID id, PurchaseNotice notice, String merchant) {
		return jdbc.sql("""
				UPDATE ingestion_events
				SET status = :status, reason = :reason, transaction_id = CAST(:transactionId AS UUID), ending = :ending,
				    merchant = :merchant, amount = CAST(:amount AS NUMERIC), operated_at = CAST(:operatedAt AS TIMESTAMP),
				    bank_authorization = :authorization
				WHERE user_id = :userId AND id = :id
				""")
			.param("userId", userId)
			.param("id", id)
			.param("ending", notice == null ? null : notice.ending())
			.param("merchant", merchant)
			.param("amount", notice == null ? null : notice.amount())
			.param("operatedAt", notice == null ? null : notice.operatedAt())
			.param("authorization", notice == null ? null : notice.authorization());
	}

	@Override
	public void delete(UUID userId, UUID id) {
		jdbc.sql("DELETE FROM ingestion_events WHERE user_id = :userId AND id = :id")
			.param("userId", userId)
			.param("id", id)
			.update();
	}

	@Override
	public void deleteAll(UUID userId) {
		jdbc.sql("DELETE FROM ingestion_events WHERE user_id = :userId").param("userId", userId).update();
	}

	@Override
	public int purge(Instant limit, int maximum) {
		int deleted = jdbc.sql("""
				DELETE FROM ingestion_events WHERE id IN (
				    SELECT id FROM ingestion_events WHERE status <> 'PENDING' AND created_at <= :limit
				    LIMIT :maximum FOR UPDATE SKIP LOCKED)
				""").param("limit", limit.atOffset(ZoneOffset.UTC)).param("maximum", maximum).update();
		return deleted + jdbc.sql("""
				UPDATE ingestion_events SET text = NULL, bank_authorization = NULL WHERE id IN (
				    SELECT id FROM ingestion_events WHERE status = 'PENDING' AND text IS NOT NULL AND created_at <= :limit
				    LIMIT :maximum FOR UPDATE SKIP LOCKED)
				""").param("limit", limit.atOffset(ZoneOffset.UTC)).param("maximum", maximum - deleted).update();
	}

}
