package io.github.ahernandez986.gastos.cards.adapter.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.cards.application.CreditAccountStore;
import io.github.ahernandez986.gastos.cards.domain.Alias;
import io.github.ahernandez986.gastos.cards.domain.Bank;
import io.github.ahernandez986.gastos.cards.domain.BusinessCalendar;
import io.github.ahernandez986.gastos.cards.domain.CardType;
import io.github.ahernandez986.gastos.cards.domain.CreditAccount;
import io.github.ahernandez986.gastos.cards.domain.CreditAccount.Card;
import io.github.ahernandez986.gastos.cards.domain.CutoffRule;
import io.github.ahernandez986.gastos.cards.domain.CutoffTerms;
import io.github.ahernandez986.gastos.cards.domain.CutoffType;
import io.github.ahernandez986.gastos.cards.domain.PeriodSchedule;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcCreditAccountStore implements CreditAccountStore {

	private final JdbcClient jdbc;

	private final BusinessCalendar calendar;

	JdbcCreditAccountStore(JdbcClient jdbc, BusinessCalendar calendar) {
		this.jdbc = jdbc;
		this.calendar = calendar;
	}

	@Override
	public List<CreditAccount> findAll(UUID userId) {
		return find(userId, null);
	}

	@Override
	public Optional<CreditAccount> findByRequest(UUID userId, UUID requestId) {
		return find(userId, requestId).stream().findFirst();
	}

	@Override
	public int count(UUID userId) {
		return jdbc.sql("SELECT count(*) FROM credit_accounts WHERE user_id = :userId")
			.param("userId", userId)
			.query(Integer.class)
			.single();
	}

	@Override
	public void add(UUID userId, UUID requestId, CreditAccount account, Instant now) {
		jdbc.sql("""
				INSERT INTO credit_accounts (id, user_id, request_id, bank, alias, notification_ending, spending_limit,
				                             starts_on, created_at)
				VALUES (:id, :userId, :requestId, :bank, :alias, :ending, :limit, :startsOn, :now)
				""")
			.param("id", account.id())
			.param("userId", userId)
			.param("requestId", requestId)
			.param("bank", account.bank().name())
			.param("alias", account.alias().value())
			.param("ending", account.notificationEnding())
			.param("limit", account.spendingLimit())
			.param("startsOn", account.schedule().startsOn())
			.param("now", now.atOffset(ZoneOffset.UTC))
			.update();
		for (CutoffRule rule : account.schedule().rules()) {
			jdbc.sql("""
					INSERT INTO cutoff_rules (id, user_id, account_id, from_period, first_month, cutoff_day, cutoff_type,
					                          payment_days)
					VALUES (:id, :userId, :accountId, :fromPeriod, :firstMonth, :day, :type, :paymentDays)
					""")
				.param("id", UUID.randomUUID())
				.param("userId", userId)
				.param("accountId", account.id())
				.param("fromPeriod", rule.fromPeriod())
				.param("firstMonth", rule.firstMonth().atDay(1))
				.param("day", rule.terms().day())
				.param("type", rule.terms().type().name())
				.param("paymentDays", rule.terms().paymentDays())
				.update();
		}
		for (Card card : account.cards()) {
			jdbc.sql("""
					INSERT INTO cards (id, user_id, account_id, ending, type, alias, created_at)
					VALUES (:id, :userId, :accountId, :ending, :type, :alias, :now)
					""")
				.param("id", card.id())
				.param("userId", userId)
				.param("accountId", account.id())
				.param("ending", card.ending())
				.param("type", card.type().name())
				.param("alias", card.alias() == null ? null : card.alias().value())
				.param("now", now.atOffset(ZoneOffset.UTC))
				.update();
		}
	}

	/** The rules and the cards go with their account. */
	@Override
	public void deleteAll(UUID userId) {
		jdbc.sql("DELETE FROM credit_accounts WHERE user_id = :userId").param("userId", userId).update();
	}

	/** @param requestId null for every account */
	private List<CreditAccount> find(UUID userId, UUID requestId) {
		Map<UUID, List<CutoffRule>> rules = new HashMap<>();
		jdbc.sql("""
				SELECT r.* FROM cutoff_rules r JOIN credit_accounts a ON a.id = r.account_id AND a.user_id = r.user_id
				WHERE a.user_id = :userId
				ORDER BY r.from_period
				""")
			.param("userId", userId)
			.query((ResultSet row) -> add(rules, row, rule(row)));
		Map<UUID, List<Card>> cards = new HashMap<>();
		jdbc.sql("""
				SELECT c.* FROM cards c JOIN credit_accounts a ON a.id = c.account_id AND a.user_id = c.user_id
				WHERE a.user_id = :userId
				ORDER BY c.created_at, c.ending
				""")
			.param("userId", userId)
			.query((ResultSet row) -> add(cards, row, card(row)));
		return jdbc.sql("""
				SELECT * FROM credit_accounts
				WHERE user_id = :userId AND (CAST(:requestId AS UUID) IS NULL OR request_id = :requestId)
				ORDER BY created_at, id
				""")
			.param("userId", userId)
			.param("requestId", requestId)
			.query((row, index) -> account(row, rules, cards))
			.list();
	}

	private CreditAccount account(ResultSet row, Map<UUID, List<CutoffRule>> rules, Map<UUID, List<Card>> cards)
			throws SQLException {
		UUID id = row.getObject("id", UUID.class);
		return new CreditAccount(id, Bank.valueOf(row.getString("bank")), new Alias(row.getString("alias")),
				row.getString("notification_ending"), row.getBigDecimal("spending_limit"),
				new PeriodSchedule(row.getObject("starts_on", LocalDate.class), rules.get(id), Map.of(), calendar),
				cards.getOrDefault(id, List.of()));
	}

	private static CutoffRule rule(ResultSet row) throws SQLException {
		return new CutoffRule(row.getInt("from_period"), YearMonth.from(row.getObject("first_month", LocalDate.class)),
				new CutoffTerms(row.getInt("cutoff_day"), CutoffType.valueOf(row.getString("cutoff_type")),
						row.getInt("payment_days")));
	}

	private static Card card(ResultSet row) throws SQLException {
		String alias = row.getString("alias");
		return new Card(row.getObject("id", UUID.class), row.getString("ending"), CardType.valueOf(row.getString("type")),
				alias == null ? null : new Alias(alias));
	}

	private static <T> void add(Map<UUID, List<T>> byAccount, ResultSet row, T value) throws SQLException {
		byAccount.computeIfAbsent(row.getObject("account_id", UUID.class), id -> new ArrayList<>()).add(value);
	}

}
