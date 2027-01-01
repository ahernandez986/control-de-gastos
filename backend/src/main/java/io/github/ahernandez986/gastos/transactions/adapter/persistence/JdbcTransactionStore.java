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
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Collectors;

import io.github.ahernandez986.gastos.cards.AccountCutoffs.MovedDays;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore;
import io.github.ahernandez986.gastos.transactions.domain.Category;
import io.github.ahernandez986.gastos.transactions.domain.CategoryChoice;
import io.github.ahernandez986.gastos.transactions.domain.FieldChange;
import io.github.ahernandez986.gastos.transactions.domain.Kind;
import io.github.ahernandez986.gastos.transactions.domain.Merchant;
import io.github.ahernandez986.gastos.transactions.domain.Movement;
import io.github.ahernandez986.gastos.transactions.domain.PeriodSpending;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcOperations;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcTransactionStore implements TransactionStore {

	private static final String INSERT = """
			INSERT INTO transactions (id, user_id, request_id, type, purchase_id, account_id, card_id, amount, merchant,
			                          date, category, installments, created_at, status, merchant_key, from_bank,
			                          category_chosen_at)
			VALUES (:id, :userId, :requestId, :type, :purchaseId, :accountId, :cardId, :amount, :merchant, :date, :category,
			        :installments, :now, :status, :merchantKey, :fromBank, CAST(:chosenAt AS TIMESTAMPTZ))
			""";

	private final JdbcClient jdbc;

	private final NamedParameterJdbcOperations batches;

	JdbcTransactionStore(JdbcClient jdbc, NamedParameterJdbcOperations batches) {
		this.jdbc = jdbc;
		this.batches = batches;
	}

	@Override
	public Optional<Stored> findByRequest(UUID userId, UUID requestId) {
		return jdbc.sql("""
				SELECT t.*, p.category AS purchase_category FROM transactions t
				LEFT JOIN transactions p ON p.id = t.purchase_id AND p.user_id = t.user_id
				WHERE t.user_id = :userId AND t.request_id = :requestId
				""")
			.param("userId", userId)
			.param("requestId", requestId)
			.query((row, index) -> stored(row))
			.optional();
	}

	@Override
	public Optional<Stored> find(UUID userId, UUID id) {
		return jdbc.sql("""
				SELECT t.*, p.category AS purchase_category FROM transactions t
				LEFT JOIN transactions p ON p.id = t.purchase_id AND p.user_id = t.user_id
				WHERE t.user_id = :userId AND t.id = :id
				""")
			.param("userId", userId)
			.param("id", id)
			.query((row, index) -> stored(row))
			.optional();
	}

	/** Its conditions are the ones of transactions_chosen_category_idx. */
	@Override
	public Optional<Category> lastChosenCategory(UUID userId, String merchantKey) {
		return jdbc.sql("""
				SELECT category FROM transactions
				WHERE user_id = :userId AND merchant_key = :merchantKey
				  AND category_chosen_at IS NOT NULL AND type = 'PURCHASE'
				ORDER BY category_chosen_at DESC
				LIMIT 1
				""")
			.param("userId", userId)
			.param("merchantKey", merchantKey)
			.query((row, index) -> Optional.ofNullable(category(row.getString("category"))))
			.optional()
			.flatMap(chosen -> chosen);
	}

	@Override
	public List<Stored> refundsOf(UUID userId, UUID purchaseId) {
		return jdbc.sql("""
				SELECT t.*, p.category AS purchase_category FROM transactions t
				JOIN transactions p ON p.id = t.purchase_id AND p.user_id = t.user_id
				WHERE t.user_id = :userId AND t.purchase_id = :purchaseId
				ORDER BY t.date DESC, t.created_at DESC, t.id DESC
				""")
			.param("userId", userId)
			.param("purchaseId", purchaseId)
			.query((row, index) -> stored(row))
			.list();
	}

	@Override
	public List<Stored> purchasesOf(UUID userId, Set<UUID> cardIds, BigDecimal amount, LocalDate first,
			LocalDate last) {
		return jdbc.sql("""
				SELECT t.*, t.category AS purchase_category FROM transactions t
				WHERE t.user_id = :userId AND t.card_id IN (:cardIds) AND t.amount = :amount
				  AND t.date BETWEEN :first AND :last AND t.type = 'PURCHASE' AND t.status = 'CONFIRMED'
				""")
			.param("userId", userId)
			.param("cardIds", cardIds)
			.param("amount", amount)
			.param("first", first)
			.param("last", last)
			.query((row, index) -> stored(row))
			.list();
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
				FROM (SELECT CASE WHEN t.status = 'CANCELLED' OR coalesce(t.installments, p.installments) IS NOT NULL THEN 0
				                  WHEN t.type = 'REFUND' THEN -t.amount ELSE t.amount END AS amount,
				             (CAST(:cardId AS UUID) IS NULL OR t.card_id IS NOT DISTINCT FROM CAST(:cardId AS UUID))
				             AND (CAST(:category AS TEXT) IS NULL
				                  OR coalesce(t.category, p.category, 'NONE') = :category) AS matches
				      FROM transactions t
				      LEFT JOIN transactions p ON p.id = t.purchase_id AND p.user_id = t.user_id
				      WHERE t.user_id = :userId AND t.account_id = :accountId
				        AND (t.moved_to_period = :period OR (t.moved_to_period IS NULL AND t.date BETWEEN :first AND :last))) AS period
				""").query((row, index) -> new Totals(money(row, "spent"), row.getInt("matching_count"),
				money(row, "matching")))
			.single();
	}

	@Override
	public List<Stored> list(Days days, Filter filter, Cursor after, int limit) {
		return in(days, filter, """
				SELECT t.*, p.category AS purchase_category FROM transactions t
				LEFT JOIN transactions p ON p.id = t.purchase_id AND p.user_id = t.user_id
				WHERE t.user_id = :userId AND t.account_id = :accountId
				  AND (t.moved_to_period = :period OR (t.moved_to_period IS NULL AND t.date BETWEEN :first AND :last))
				  AND (CAST(:cardId AS UUID) IS NULL OR t.card_id = CAST(:cardId AS UUID))
				  AND (CAST(:category AS TEXT) IS NULL OR coalesce(t.category, p.category, 'NONE') = :category)
				  AND (CAST(:afterId AS UUID) IS NULL
				       OR (t.date, t.created_at, t.id) < (CAST(:afterDate AS DATE), CAST(:afterMoment AS TIMESTAMPTZ),
				                                    CAST(:afterId AS UUID)))
				ORDER BY t.date DESC, t.created_at DESC, t.id DESC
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
			.param("period", days.period())
			.param("first", days.first())
			.param("last", days.last())
			.param("cardId", filter.cardId())
			.param("category", name);
	}

	@Override
	public List<PeriodPart> parts(UUID userId, UUID accountId, List<Days> periods) {
		return jdbc.sql("""
				SELECT d.period, t.card_id, coalesce(t.category, p.category) AS counted_category,
				       sum(CASE t.type WHEN 'REFUND' THEN -t.amount ELSE t.amount END) AS spent
				FROM transactions t
				JOIN unnest(CAST(ARRAY[:periods] AS INTEGER[]), CAST(ARRAY[:first] AS DATE[]), CAST(ARRAY[:last] AS DATE[]))
				     AS d (period, first_day, last_day)
				  ON t.moved_to_period = d.period
				     OR (t.moved_to_period IS NULL AND t.date BETWEEN d.first_day AND d.last_day)
				LEFT JOIN transactions p ON p.id = t.purchase_id AND p.user_id = t.user_id
				WHERE t.user_id = :userId AND t.account_id = :accountId
				  AND t.installments IS NULL AND p.installments IS NULL AND t.status = 'CONFIRMED'
				GROUP BY d.period, t.card_id, counted_category
				""")
			.param("userId", userId)
			.param("accountId", accountId)
			.param("periods", periods.stream().map(Days::period).toList())
			.param("first", periods.stream().map(Days::first).toList())
			.param("last", periods.stream().map(Days::last).toList())
			.query((row, index) -> new PeriodPart(row.getInt("period"),
					new PeriodSpending.Part(row.getObject("card_id", UUID.class),
							category(row.getString("counted_category")), money(row, "spent"))))
			.list();
	}

	@Override
	public List<Stored> planned(UUID userId, List<UUID> accountIds) {
		return jdbc.sql("""
				SELECT t.*, p.category AS purchase_category FROM transactions t
				LEFT JOIN transactions p ON p.id = t.purchase_id AND p.user_id = t.user_id
				WHERE t.user_id = :userId AND t.account_id IN (:accounts)
				  AND (t.installments IS NOT NULL OR p.installments IS NOT NULL) AND t.status = 'CONFIRMED'
				""")
			.param("userId", userId)
			.param("accounts", accountIds)
			.query((row, index) -> stored(row))
			.list();
	}

	@Override
	public Listing datedFrom(Days days, LocalDate from, int limit) {
		AtomicInteger count = new AtomicInteger();
		List<Stored> newest = jdbc.sql("""
				SELECT t.*, p.category AS purchase_category, count(*) OVER () AS total
				FROM transactions t
				LEFT JOIN transactions p ON p.id = t.purchase_id AND p.user_id = t.user_id
				WHERE t.user_id = :userId AND t.account_id = :accountId AND t.moved_to_period IS NULL
				  AND t.date BETWEEN :from AND :last AND t.status = 'CONFIRMED'
				ORDER BY t.date DESC, t.created_at DESC, t.id DESC
				LIMIT :limit
				""")
			.param("userId", days.userId())
			.param("accountId", days.accountId())
			.param("from", from)
			.param("last", days.last())
			.param("limit", limit)
			.query((row, index) -> {
				count.set(row.getInt("total"));
				return stored(row);
			})
			.list();
		return new Listing(count.get(), newest);
	}

	@Override
	public Relocations relocated(UUID userId, UUID accountId, List<MovedDays> days, int limit) {
		if (days.isEmpty()) {
			return new Relocations(0, List.of());
		}
		AtomicInteger count = new AtomicInteger();
		List<Relocated> newest = jdbc.sql("""
				SELECT t.*, p.category AS purchase_category, d.from_period, d.to_period, count(*) OVER () AS total
				FROM transactions t
				JOIN unnest(CAST(ARRAY[:first] AS DATE[]), CAST(ARRAY[:last] AS DATE[]), CAST(ARRAY[:from] AS INTEGER[]),
				            CAST(ARRAY[:to] AS INTEGER[])) AS d (first_day, last_day, from_period, to_period)
				  ON t.date BETWEEN d.first_day AND d.last_day
				LEFT JOIN transactions p ON p.id = t.purchase_id AND p.user_id = t.user_id
				WHERE t.user_id = :userId AND t.account_id = :accountId AND t.moved_to_period IS NULL
				  AND t.status = 'CONFIRMED'
				ORDER BY t.date DESC, t.created_at DESC, t.id DESC
				LIMIT :limit
				""")
			.param("userId", userId)
			.param("accountId", accountId)
			.param("first", days.stream().map(MovedDays::first).toList())
			.param("last", days.stream().map(MovedDays::last).toList())
			.param("from", days.stream().map(MovedDays::fromPeriod).toList())
			.param("to", days.stream().map(MovedDays::toPeriod).toList())
			.param("limit", limit)
			.query((row, index) -> {
				count.set(row.getInt("total"));
				return new Relocated(stored(row), row.getInt("from_period"), row.getInt("to_period"));
			})
			.list();
		return new Relocations(count.get(), newest);
	}

	@Override
	public List<Stored> movedByHand(UUID userId, UUID accountId, List<Integer> periods, List<MovedDays> days,
			int limit) {
		return jdbc.sql("""
				SELECT t.*, p.category AS purchase_category FROM transactions t
				LEFT JOIN transactions p ON p.id = t.purchase_id AND p.user_id = t.user_id
				WHERE t.user_id = :userId AND t.account_id = :accountId
				  AND (t.moved_to_period IN (:periods)
				       OR (t.moved_to_period IS NOT NULL
				           AND EXISTS (SELECT FROM unnest(CAST(:first AS DATE[]), CAST(:last AS DATE[])) AS d (first_day, last_day)
				                       WHERE t.date BETWEEN d.first_day AND d.last_day)))
				ORDER BY t.date DESC, t.created_at DESC, t.id DESC
				LIMIT :limit
				""")
			.param("userId", userId)
			.param("accountId", accountId)
			.param("periods", periods)
			.param("first", arrayOf(days, MovedDays::first))
			.param("last", arrayOf(days, MovedDays::last))
			.param("limit", limit)
			.query((row, index) -> stored(row))
			.list();
	}

	@Override
	public int lastPeriodMovedTo(UUID userId, UUID accountId) {
		return jdbc.sql("""
				SELECT coalesce(max(moved_to_period), 0) FROM transactions
				WHERE user_id = :userId AND account_id = :accountId
				""")
			.param("userId", userId)
			.param("accountId", accountId)
			.query(Integer.class)
			.single();
	}

	@Override
	public int count(UUID userId) {
		return jdbc.sql("SELECT count(*) FROM transactions WHERE user_id = :userId")
			.param("userId", userId)
			.query(Integer.class)
			.single();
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
		jdbc.sql(INSERT).paramSource(row(userId, requestId, transaction)).update();
	}

	@Override
	public void addAll(UUID userId, List<Stored> transactions) {
		batches.batchUpdate(INSERT, transactions.stream()
			.map(transaction -> row(userId, UUID.randomUUID(), transaction))
			.toArray(SqlParameterSource[]::new));
	}

	private static SqlParameterSource row(UUID userId, UUID requestId, Stored transaction) {
		Movement movement = transaction.movement();
		return new MapSqlParameterSource().addValue("id", transaction.id())
			.addValue("userId", userId)
			.addValue("requestId", requestId)
			.addValue("type", transaction.kind().type().name())
			.addValue("purchaseId", transaction.kind().purchaseId())
			.addValue("accountId", movement.accountId())
			.addValue("cardId", movement.cardId())
			.addValue("amount", movement.amount())
			.addValue("merchant", movement.merchant().value())
			.addValue("date", movement.date())
			.addValue("category", movement.category() == null ? null : movement.category().name())
			.addValue("installments", transaction.installments())
			.addValue("now", transaction.createdAt().atOffset(ZoneOffset.UTC))
			.addValue("status", status(transaction))
			.addValue("merchantKey", transaction.choice().merchantKey())
			.addValue("fromBank", transaction.choice().fromBank())
			.addValue("chosenAt", chosenAt(transaction));
	}

	@Override
	public void update(UUID userId, Stored transaction, List<FieldChange> changes, Instant now) {
		Movement movement = transaction.movement();
		jdbc.sql("""
				UPDATE transactions
				SET version = :version, account_id = :accountId, card_id = :cardId, amount = :amount,
				    merchant = :merchant, date = :date, category = :category, moved_to_period = :movedToPeriod,
				    installments = :installments, status = :status, merchant_key = :merchantKey,
				    category_chosen_at = CAST(:chosenAt AS TIMESTAMPTZ)
				WHERE id = :id AND user_id = :userId
				""")
			.param("id", transaction.id())
			.param("userId", userId)
			.param("version", transaction.version())
			.param("accountId", movement.accountId())
			.param("cardId", movement.cardId())
			.param("amount", movement.amount())
			.param("merchant", movement.merchant().value())
			.param("date", movement.date())
			.param("category", movement.category() == null ? null : movement.category().name())
			.param("movedToPeriod", transaction.movedToPeriod())
			.param("installments", transaction.installments())
			.param("status", status(transaction))
			.param("merchantKey", transaction.choice().merchantKey())
			.param("chosenAt", chosenAt(transaction))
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
		Category category = category(row.getString("category"));
		Kind kind = new Kind(Kind.Type.valueOf(row.getString("type")), row.getObject("purchase_id", UUID.class));
		return new Stored(row.getObject("id", UUID.class), row.getInt("version"), kind,
				new Movement(row.getObject("account_id", UUID.class), row.getObject("card_id", UUID.class),
						row.getBigDecimal("amount"), new Merchant(row.getString("merchant")),
						row.getObject("date", LocalDate.class), category),
				kind.linked() ? category(row.getString("purchase_category")) : category,
				row.getObject("moved_to_period", Integer.class), row.getObject("installments", Integer.class),
				instant(row, "created_at"), row.getString("status").equals("CANCELLED"),
				new CategoryChoice(row.getString("merchant_key"), row.getBoolean("from_bank"),
						row.getObject("category_chosen_at") == null ? null : instant(row, "category_chosen_at")));
	}

	private static OffsetDateTime chosenAt(Stored transaction) {
		Instant chosenAt = transaction.choice().chosenAt();
		return chosenAt == null ? null : chosenAt.atOffset(ZoneOffset.UTC);
	}

	private static String status(Stored transaction) {
		return transaction.cancelled() ? "CANCELLED" : "CONFIRMED";
	}

	/** ARRAY[...] does not accept an empty list. */
	private static String arrayOf(List<MovedDays> days, Function<MovedDays, LocalDate> day) {
		return days.stream().map(day).map(LocalDate::toString).collect(Collectors.joining(",", "{", "}"));
	}

	private static Category category(String name) {
		return name == null ? null : Category.valueOf(name);
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		return row.getObject(column, OffsetDateTime.class).toInstant();
	}

	private static BigDecimal money(ResultSet row, String column) throws SQLException {
		return row.getBigDecimal(column).setScale(2, RoundingMode.UNNECESSARY);
	}

}
