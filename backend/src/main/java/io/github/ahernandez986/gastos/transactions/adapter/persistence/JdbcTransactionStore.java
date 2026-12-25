package io.github.ahernandez986.gastos.transactions.adapter.persistence;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.transactions.application.TransactionStore;
import io.github.ahernandez986.gastos.transactions.domain.Category;
import io.github.ahernandez986.gastos.transactions.domain.FieldChange;
import io.github.ahernandez986.gastos.transactions.domain.Merchant;
import io.github.ahernandez986.gastos.transactions.domain.Purchase;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcTransactionStore implements TransactionStore {

	private final JdbcClient jdbc;

	JdbcTransactionStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<Stored> findByRequest(UUID userId, UUID requestId) {
		return jdbc.sql("SELECT * FROM transactions WHERE user_id = :userId AND request_id = :requestId")
			.param("userId", userId)
			.param("requestId", requestId)
			.query((row, index) -> stored(row))
			.optional();
	}

	@Override
	public Optional<Stored> find(UUID userId, UUID id) {
		return jdbc.sql("SELECT * FROM transactions WHERE user_id = :userId AND id = :id")
			.param("userId", userId)
			.param("id", id)
			.query((row, index) -> stored(row))
			.optional();
	}

	@Override
	public List<PastChange> changesOf(UUID userId, UUID id) {
		return jdbc.sql("""
				SELECT field, old_value, new_value, changed_at FROM transaction_changes
				WHERE user_id = :userId AND transaction_id = :id
				ORDER BY version DESC, field
				""")
			.param("userId", userId)
			.param("id", id)
			.query((row, index) -> new PastChange(new FieldChange(FieldChange.Field.valueOf(row.getString("field")),
					row.getString("old_value"), row.getString("new_value")), instant(row, "changed_at")))
			.list();
	}

	@Override
	public Totals totals(Days days, Filter filter) {
		return in(days, filter, """
				SELECT coalesce(sum(amount), 0) AS spent, count(*) FILTER (WHERE matches) AS matching_count,
				       coalesce(sum(amount) FILTER (WHERE matches), 0) AS matching
				FROM (SELECT amount, (CAST(:cardId AS UUID) IS NULL OR card_id IS NOT DISTINCT FROM CAST(:cardId AS UUID))
				             AND (CAST(:category AS TEXT) IS NULL OR coalesce(category, 'NONE') = :category) AS matches
				      FROM transactions
				      WHERE user_id = :userId AND account_id = :accountId AND date BETWEEN :first AND :last) AS period
				""").query((row, index) -> new Totals(money(row, "spent"), row.getInt("matching_count"),
				money(row, "matching")))
			.single();
	}

	@Override
	public List<Stored> list(Days days, Filter filter, Cursor after, int limit) {
		return in(days, filter, """
				SELECT * FROM transactions
				WHERE user_id = :userId AND account_id = :accountId AND date BETWEEN :first AND :last
				  AND (CAST(:cardId AS UUID) IS NULL OR card_id = CAST(:cardId AS UUID))
				  AND (CAST(:category AS TEXT) IS NULL OR coalesce(category, 'NONE') = :category)
				  AND (CAST(:afterId AS UUID) IS NULL
				       OR (date, created_at, id) < (CAST(:afterDate AS DATE), CAST(:afterMoment AS TIMESTAMPTZ),
				                                    CAST(:afterId AS UUID)))
				ORDER BY date DESC, created_at DESC, id DESC
				LIMIT :limit
				""").param("afterId", after == null ? null : after.id())
			.param("afterDate", after == null ? null : after.date())
			.param("afterMoment", after == null ? null : after.createdAt().atOffset(ZoneOffset.UTC))
			.param("limit", limit)
			.query((row, index) -> stored(row))
			.list();
	}

	private JdbcClient.StatementSpec in(Days days, Filter filter, String sql) {
		CategoryFilter category = filter.category();
		String name = category == null ? null : category.category() == null ? "NONE" : category.category().name();
		return jdbc.sql(sql)
			.param("userId", days.userId())
			.param("accountId", days.accountId())
			.param("first", days.first())
			.param("last", days.last())
			.param("cardId", filter.cardId())
			.param("category", name);
	}

	@Override
	public int countSince(UUID userId, Instant from) {
		return jdbc.sql("SELECT count(*) FROM transactions WHERE user_id = :userId AND created_at >= :from")
			.param("userId", userId)
			.param("from", from.atOffset(ZoneOffset.UTC))
			.query(Integer.class)
			.single();
	}

	@Override
	public int countEditsSince(UUID userId, Instant from) {
		return jdbc.sql("""
				SELECT count(DISTINCT (transaction_id, version)) FROM transaction_changes
				WHERE user_id = :userId AND changed_at >= :from
				""")
			.param("userId", userId)
			.param("from", from.atOffset(ZoneOffset.UTC))
			.query(Integer.class)
			.single();
	}

	@Override
	public void add(UUID userId, UUID requestId, Stored transaction) {
		Purchase purchase = transaction.purchase();
		jdbc.sql("""
				INSERT INTO transactions (id, user_id, request_id, account_id, card_id, amount, merchant, date, category,
				                          created_at)
				VALUES (:id, :userId, :requestId, :accountId, :cardId, :amount, :merchant, :date, :category, :now)
				""")
			.param("id", transaction.id())
			.param("userId", userId)
			.param("requestId", requestId)
			.param("accountId", purchase.accountId())
			.param("cardId", purchase.cardId())
			.param("amount", purchase.amount())
			.param("merchant", purchase.merchant().value())
			.param("date", purchase.date())
			.param("category", purchase.category() == null ? null : purchase.category().name())
			.param("now", transaction.createdAt().atOffset(ZoneOffset.UTC))
			.update();
	}

	@Override
	public void update(UUID userId, Stored transaction, List<FieldChange> changes, Instant now) {
		Purchase purchase = transaction.purchase();
		jdbc.sql("""
				UPDATE transactions
				SET version = :version, account_id = :accountId, card_id = :cardId, amount = :amount,
				    merchant = :merchant, date = :date, category = :category
				WHERE id = :id AND user_id = :userId
				""")
			.param("id", transaction.id())
			.param("userId", userId)
			.param("version", transaction.version())
			.param("accountId", purchase.accountId())
			.param("cardId", purchase.cardId())
			.param("amount", purchase.amount())
			.param("merchant", purchase.merchant().value())
			.param("date", purchase.date())
			.param("category", purchase.category() == null ? null : purchase.category().name())
			.update();
		for (FieldChange change : changes) {
			jdbc.sql("""
					INSERT INTO transaction_changes (id, user_id, transaction_id, version, field, old_value, new_value,
					                                 changed_at)
					VALUES (:id, :userId, :transactionId, :version, :field, :oldValue, :newValue, :now)
					""")
				.param("id", UUID.randomUUID())
				.param("userId", userId)
				.param("transactionId", transaction.id())
				.param("version", transaction.version())
				.param("field", change.field().name())
				.param("oldValue", change.oldValue())
				.param("newValue", change.newValue())
				.param("now", now.atOffset(ZoneOffset.UTC))
				.update();
		}
	}

	@Override
	public void delete(UUID userId, UUID id) {
		jdbc.sql("DELETE FROM transactions WHERE user_id = :userId AND id = :id")
			.param("userId", userId)
			.param("id", id)
			.update();
	}

	/** The history goes with its transactions. */
	@Override
	public void deleteAll(UUID userId) {
		jdbc.sql("DELETE FROM transactions WHERE user_id = :userId").param("userId", userId).update();
	}

	private static Stored stored(ResultSet row) throws SQLException {
		String category = row.getString("category");
		return new Stored(row.getObject("id", UUID.class), row.getInt("version"),
				new Purchase(row.getObject("account_id", UUID.class), row.getObject("card_id", UUID.class),
						row.getBigDecimal("amount"), new Merchant(row.getString("merchant")),
						row.getObject("date", LocalDate.class), category == null ? null : Category.valueOf(category)),
				instant(row, "created_at"));
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		return row.getObject(column, OffsetDateTime.class).toInstant();
	}

	private static BigDecimal money(ResultSet row, String column) throws SQLException {
		return row.getBigDecimal(column).setScale(2, RoundingMode.UNNECESSARY);
	}

}
