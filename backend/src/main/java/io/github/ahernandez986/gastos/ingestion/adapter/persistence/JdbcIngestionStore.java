package io.github.ahernandez986.gastos.ingestion.adapter.persistence;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.ingestion.application.IngestionStore;
import io.github.ahernandez986.gastos.ingestion.application.PendingNotifications.Pending;
import io.github.ahernandez986.gastos.ingestion.domain.NotificationText;
import io.github.ahernandez986.gastos.ingestion.domain.PendingNotification;
import io.github.ahernandez986.gastos.ingestion.domain.PurchaseNotice;
import io.github.ahernandez986.gastos.ingestion.domain.PurchaseNotice.Type;
import io.github.ahernandez986.gastos.ingestion.domain.Reason;
import io.github.ahernandez986.gastos.ingestion.domain.Source;
import io.github.ahernandez986.gastos.ingestion.domain.Status;
import org.springframework.jdbc.core.ResultSetExtractor;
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

	/** The indexes ingestion_events_same_purchase_idx and ingestion_events_same_moment_idx have the same columns. */
	@Override
	public Optional<Status> samePurchase(UUID userId, UUID id, Source source, PurchaseNotice notice) {
		if (notice.authorization() == null) {
			return sameMoment(userId, id, source, notice);
		}
		return jdbc.sql("""
				SELECT status FROM ingestion_events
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
			.query(Status.class)
			.optional();
	}

	/** A merchant that was not allowed is not there to compare it. */
	private Optional<Status> sameMoment(UUID userId, UUID id, Source source, PurchaseNotice notice) {
		return jdbc.sql("""
				SELECT status FROM ingestion_events
				WHERE user_id = :userId AND id <> :id AND source = :source AND type = :type AND ending = :ending
				  AND (merchant = :merchant OR merchant IS NULL) AND amount = :amount
				  AND operated_at = CAST(:operatedAt AS TIMESTAMP)
				LIMIT 1
				""")
			.param("userId", userId)
			.param("id", id)
			.param("source", source.name())
			.param("type", notice.type().name())
			.param("ending", notice.ending())
			.param("merchant", notice.merchant())
			.param("amount", notice.amount())
			.param("operatedAt", notice.operatedAt())
			.query(Status.class)
			.optional();
	}

	@Override
	public Map<UUID, String> merchantsOf(UUID userId, Source source, BigDecimal amount) {
		Map<UUID, String> merchants = new HashMap<>();
		jdbc.sql("""
				SELECT transaction_id, merchant FROM ingestion_events
				WHERE user_id = :userId AND source = :source AND status = 'RECORDED' AND type = 'PURCHASE'
				  AND amount = :amount AND merchant IS NOT NULL
				""")
			.param("userId", userId)
			.param("source", source.name())
			.param("amount", amount)
			.query(row -> {
				merchants.put(row.getObject("transaction_id", UUID.class), row.getString("merchant"));
			});
		return merchants;
	}

	@Override
	public Optional<String> merchantOf(UUID userId, UUID id) {
		return jdbc.sql("""
				SELECT merchant FROM ingestion_events WHERE user_id = :userId AND id = :id AND merchant IS NOT NULL
				""").param("userId", userId).param("id", id).query(String.class).optional();
	}

	@Override
	public Optional<Status> sameText(UUID userId, UUID id, Source source, NotificationText text) {
		return jdbc.sql("""
				SELECT status FROM ingestion_events
				WHERE user_id = :userId AND id <> :id AND source = :source AND reason IS DISTINCT FROM :unread
				  AND text = :text
				LIMIT 1
				""")
			.param("userId", userId)
			.param("id", id)
			.param("source", source.name())
			.param("unread", Reason.NOT_READ.name())
			.param("text", text.value())
			.query(Status.class)
			.optional();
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
				SET status = :status, reason = :reason, transaction_id = CAST(:transactionId AS UUID), type = :type, ending = :ending,
				    merchant = :merchant, amount = CAST(:amount AS NUMERIC), operated_at = CAST(:operatedAt AS TIMESTAMP),
				    bank_authorization = :authorization
				WHERE user_id = :userId AND id = :id
				""")
			.param("userId", userId)
			.param("id", id)
			.param("type", (notice == null ? Type.PURCHASE : notice.type()).name())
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
	public Optional<Status> statusOf(UUID userId, UUID id) {
		return jdbc.sql("SELECT status FROM ingestion_events WHERE user_id = :userId AND id = :id")
			.param("userId", userId)
			.param("id", id)
			.query(Status.class)
			.optional();
	}

	@Override
	public void resolve(UUID userId, UUID id, Status status, UUID transactionId) {
		jdbc.sql("""
				UPDATE ingestion_events
				SET status = :status, reason = NULL, transaction_id = CAST(:transactionId AS UUID)
				WHERE user_id = :userId AND id = :id AND status = 'PENDING'
				""")
			.param("userId", userId)
			.param("id", id)
			.param("status", status.name())
			.param("transactionId", transactionId)
			.update();
	}

	/** Each row repeats the totals, which PostgreSQL counts before the limit. */
	@Override
	public Pending pending(UUID userId, Instant textsAfter, int maximum) {
		return jdbc.sql("""
				SELECT id, source, type, reason, ending, merchant, amount, operated_at, created_at,
				       CASE WHEN (merchant IS NULL OR amount IS NULL) AND created_at > :textsAfter THEN text END AS text,
				       count(*) OVER () AS total, count(amount) OVER () AS with_amount,
				       coalesce(sum(amount) FILTER (WHERE type = 'PURCHASE') OVER (), 0.00) AS known_amount
				FROM ingestion_events
				WHERE user_id = :userId AND status = 'PENDING'
				ORDER BY created_at DESC, id
				LIMIT :maximum
				""")
			.param("userId", userId)
			.param("textsAfter", textsAfter.atOffset(ZoneOffset.UTC))
			.param("maximum", maximum)
			.query((ResultSetExtractor<Pending>) JdbcIngestionStore::pending);
	}

	private static Pending pending(ResultSet rows) throws SQLException {
		List<PendingNotification> latest = new ArrayList<>();
		int total = 0;
		int withAmount = 0;
		BigDecimal knownAmount = new BigDecimal("0.00");
		while (rows.next()) {
			total = rows.getInt("total");
			withAmount = rows.getInt("with_amount");
			knownAmount = rows.getBigDecimal("known_amount");
			latest.add(new PendingNotification(rows.getObject("id", UUID.class), Source.valueOf(rows.getString("source")),
					Type.valueOf(rows.getString("type")), Reason.valueOf(rows.getString("reason")), rows.getString("ending"), rows.getString("merchant"),
					rows.getBigDecimal("amount"), rows.getObject("operated_at", LocalDateTime.class),
					rows.getString("text"), rows.getObject("created_at", OffsetDateTime.class).toInstant()));
		}
		return new Pending(total, total - withAmount, knownAmount, latest);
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
