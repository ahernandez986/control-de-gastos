package io.github.ahernandez986.gastos.transactions.adapter.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.transactions.application.TransactionStore;
import io.github.ahernandez986.gastos.transactions.domain.Category;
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
	public int countSince(UUID userId, Instant from) {
		return jdbc.sql("SELECT count(*) FROM transactions WHERE user_id = :userId AND created_at >= :from")
			.param("userId", userId)
			.param("from", from.atOffset(ZoneOffset.UTC))
			.query(Integer.class)
			.single();
	}

	@Override
	public void add(UUID userId, UUID requestId, Stored transaction, Instant now) {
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
			.param("now", now.atOffset(ZoneOffset.UTC))
			.update();
	}

	@Override
	public void deleteAll(UUID userId) {
		jdbc.sql("DELETE FROM transactions WHERE user_id = :userId").param("userId", userId).update();
	}

	private static Stored stored(ResultSet row) throws SQLException {
		String category = row.getString("category");
		return new Stored(row.getObject("id", UUID.class),
				new Purchase(row.getObject("account_id", UUID.class), row.getObject("card_id", UUID.class),
						row.getBigDecimal("amount"), new Merchant(row.getString("merchant")),
						row.getObject("date", LocalDate.class), category == null ? null : Category.valueOf(category)));
	}

}
