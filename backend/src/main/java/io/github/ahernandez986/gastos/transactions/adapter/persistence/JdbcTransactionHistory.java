package io.github.ahernandez986.gastos.transactions.adapter.persistence;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import io.github.ahernandez986.gastos.cards.TransactionHistory;
import io.github.ahernandez986.gastos.transactions.application.PlannedPurchase;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Only adds up what this module stored. The accounts know their periods. */
@Repository
class JdbcTransactionHistory implements TransactionHistory {

	private final JdbcClient jdbc;

	private final TransactionStore transactions;

	JdbcTransactionHistory(JdbcClient jdbc, TransactionStore transactions) {
		this.jdbc = jdbc;
		this.transactions = transactions;
	}

	@Override
	public Set<UUID> accountsAndCardsOf(UUID userId) {
		return jdbc.sql("""
				SELECT account_id FROM transactions WHERE user_id = :userId
				UNION
				SELECT card_id FROM transactions WHERE user_id = :userId AND card_id IS NOT NULL
				""").param("userId", userId).query(UUID.class).set();
	}

	/** Two queries, because the database is far from the application. */
	@Override
	public Activity activityOf(UUID userId, List<Days> periods) {
		if (periods.isEmpty()) {
			// Nothing can be recorded without an account.
			return Activity.NONE;
		}
		Set<UUID> used = new HashSet<>();
		Map<UUID, BigDecimal> spent = new HashMap<>();
		List<LastUse> uses = jdbc.sql("""
				SELECT t.account_id, t.card_id,
				       coalesce(sum(CASE t.type WHEN 'REFUND' THEN -t.amount ELSE t.amount END)
				                FILTER (WHERE t.status = 'CONFIRMED' AND t.installments IS NULL AND bought.installments IS NULL
				                        AND (t.moved_to_period = p.period OR (t.moved_to_period IS NULL
				                               AND t.date BETWEEN p.first_day AND p.last_day))), 0) AS spent
				FROM transactions t
				LEFT JOIN unnest(CAST(ARRAY[:accounts] AS UUID[]), CAST(ARRAY[:periods] AS INTEGER[]),
				                 CAST(ARRAY[:first] AS DATE[]), CAST(ARRAY[:last] AS DATE[]))
				          AS p (account_id, period, first_day, last_day)
				  ON p.account_id = t.account_id
				LEFT JOIN transactions bought ON bought.id = t.purchase_id AND bought.user_id = t.user_id
				WHERE t.user_id = :userId
				GROUP BY t.account_id, t.card_id
				ORDER BY max(t.created_at) DESC
				""")
			.param("userId", userId)
			.param("accounts", periods.stream().map(Days::accountId).toList())
			.param("periods", periods.stream().map(Days::period).toList())
			.param("first", periods.stream().map(Days::first).toList())
			.param("last", periods.stream().map(Days::last).toList())
			.query((row, index) -> {
				LastUse use = new LastUse(row.getObject("account_id", UUID.class), row.getObject("card_id", UUID.class));
				used.add(use.accountId());
				if (use.cardId() != null) {
					used.add(use.cardId());
				}
				spent.merge(use.accountId(), row.getBigDecimal("spent").setScale(2, RoundingMode.UNNECESSARY),
						BigDecimal::add);
				return use;
			})
			.list();
		addInstallments(userId, periods, spent);
		return new Activity(used, spent, uses.isEmpty() ? null : uses.getFirst());
	}

	private void addInstallments(UUID userId, List<Days> periods, Map<UUID, BigDecimal> spent) {
		Map<UUID, Days> byAccount = periods.stream().collect(Collectors.toMap(Days::accountId, Function.identity()));
		List<Stored> planned = transactions.planned(userId, List.copyOf(byAccount.keySet()));
		for (PlannedPurchase purchase : PlannedPurchase.allOf(planned, account -> byAccount.get(account).calendar())) {
			UUID account = purchase.purchase().movement().accountId();
			purchase.partsIn(byAccount.get(account).period())
				.forEach(part -> spent.merge(account, part.amount(), BigDecimal::add));
		}
	}

}
