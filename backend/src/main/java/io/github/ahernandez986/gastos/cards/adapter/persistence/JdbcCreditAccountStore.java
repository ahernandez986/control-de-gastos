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
import java.util.TreeMap;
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
		return find(userId, null, null);
	}

	@Override
	public Optional<CreditAccount> findByRequest(UUID userId, UUID requestId) {
		return find(userId, null, requestId).stream().findFirst();
	}

	@Override
	public Optional<CreditAccount> find(UUID userId, UUID accountId) {
		return find(userId, accountId, null).stream().findFirst();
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
				INSERT INTO credit_accounts (id, user_id, request_id, version, bank, alias, notification_ending,
				                             spending_limit, starts_on, archived, created_at)
				VALUES (:id, :userId, :requestId, :version, :bank, :alias, :ending, :limit, :startsOn, :archived, :now)
				""")
			.param("id", account.id())
			.param("userId", userId)
			.param("requestId", requestId)
			.param("version", account.version())
			.param("bank", account.bank().name())
			.param("alias", account.alias().value())
			.param("ending", account.notificationEnding())
			.param("limit", account.spendingLimit())
			.param("startsOn", account.schedule().startsOn())
			.param("archived", account.archived())
			.param("now", now.atOffset(ZoneOffset.UTC))
			.update();
		for (CutoffRule rule : account.schedule().rules()) {
			addRule(userId, account.id(), rule);
		}
		saveCards(userId, account, now);
	}

	/** Without the bank and the start date, which never change. */
	@Override
	public void update(UUID userId, CreditAccount account, Instant now) {
		jdbc.sql("""
				UPDATE credit_accounts
				SET version = :version, alias = :alias, notification_ending = :ending, spending_limit = :limit,
				    archived = :archived
				WHERE id = :id AND user_id = :userId
				""")
			.param("id", account.id())
			.param("userId", userId)
			.param("version", account.version())
			.param("alias", account.alias().value())
			.param("ending", account.notificationEnding())
			.param("limit", account.spendingLimit())
			.param("archived", account.archived())
			.update();
		// Only the last rule can be new.
		CutoffRule last = account.schedule().rules().getLast();
		jdbc.sql("""
				DELETE FROM cutoff_rules
				WHERE account_id = :accountId AND user_id = :userId AND from_period >= :fromPeriod
				""")
			.param("accountId", account.id())
			.param("userId", userId)
			.param("fromPeriod", last.fromPeriod())
			.update();
		addRule(userId, account.id(), last);
		saveCutoffs(userId, account);
		// PostgreSQL does not accept an empty list, and no card has this identifier.
		List<UUID> kept = new ArrayList<>(account.cards().stream().map(Card::id).toList());
		kept.add(account.id());
		jdbc.sql("DELETE FROM cards WHERE account_id = :accountId AND user_id = :userId AND id NOT IN (:kept)")
			.param("accountId", account.id())
			.param("userId", userId)
			.param("kept", kept)
			.update();
		saveCards(userId, account, now);
	}

	@Override
	public void delete(UUID userId, UUID accountId) {
		jdbc.sql("DELETE FROM credit_accounts WHERE id = :id AND user_id = :userId")
			.param("id", accountId)
			.param("userId", userId)
			.update();
	}

	private void addRule(UUID userId, UUID accountId, CutoffRule rule) {
		jdbc.sql("""
				INSERT INTO cutoff_rules (id, user_id, account_id, from_period, first_month, cutoff_day, cutoff_type,
				                          payment_days)
				VALUES (:id, :userId, :accountId, :fromPeriod, :firstMonth, :day, :type, :paymentDays)
				""")
			.param("id", UUID.randomUUID())
			.param("userId", userId)
			.param("accountId", accountId)
			.param("fromPeriod", rule.fromPeriod())
			.param("firstMonth", rule.firstMonth().atDay(1))
			.param("day", rule.terms().day())
			.param("type", rule.terms().type().name())
			.param("paymentDays", rule.terms().paymentDays())
			.update();
	}

	/** Leaves only the confirmed ones that it has now. One statement writes all of them. */
	private void saveCutoffs(UUID userId, CreditAccount account) {
		jdbc.sql("DELETE FROM statement_cutoffs WHERE account_id = :accountId AND user_id = :userId")
			.param("accountId", account.id())
			.param("userId", userId)
			.update();
		Map<Integer, LocalDate> cutoffs = new TreeMap<>(account.schedule().confirmedCutoffs());
		if (!cutoffs.isEmpty()) {
			jdbc.sql("""
					INSERT INTO statement_cutoffs (user_id, account_id, period, cutoff)
					SELECT :userId, :accountId, c.period, c.cutoff
					FROM unnest(CAST(ARRAY[:periods] AS INTEGER[]), CAST(ARRAY[:cutoffs] AS DATE[])) AS c (period, cutoff)
					""")
				.param("userId", userId)
				.param("accountId", account.id())
				.param("periods", cutoffs.keySet())
				.param("cutoffs", cutoffs.values())
				.update();
		}
	}

	/** Creates the new ones. The others keep their date. */
	private void saveCards(UUID userId, CreditAccount account, Instant now) {
		for (Card card : account.cards()) {
			jdbc.sql("""
					INSERT INTO cards (id, user_id, account_id, ending, type, alias, active, created_at)
					VALUES (:id, :userId, :accountId, :ending, :type, :alias, :active, :now)
					ON CONFLICT (id) DO UPDATE
					SET ending = excluded.ending, type = excluded.type, alias = excluded.alias, active = excluded.active
					WHERE cards.user_id = excluded.user_id AND cards.account_id = excluded.account_id
					""")
				.param("id", card.id())
				.param("userId", userId)
				.param("accountId", account.id())
				.param("ending", card.ending())
				.param("type", card.type().name())
				.param("alias", card.alias() == null ? null : card.alias().value())
				.param("active", card.active())
				.param("now", now.atOffset(ZoneOffset.UTC))
				.update();
		}
	}

	/** The rules, the cutoffs and the cards go with their account. */
	@Override
	public void deleteAll(UUID userId) {
		jdbc.sql("DELETE FROM credit_accounts WHERE user_id = :userId").param("userId", userId).update();
	}

	/** Null in both for every account of the user. */
	private List<CreditAccount> find(UUID userId, UUID accountId, UUID requestId) {
		Map<UUID, List<CutoffRule>> rules = new HashMap<>();
		jdbc.sql("""
				SELECT r.* FROM cutoff_rules r JOIN credit_accounts a ON a.id = r.account_id AND a.user_id = r.user_id
				WHERE a.user_id = :userId
				ORDER BY r.from_period
				""")
			.param("userId", userId)
			.query((ResultSet row) -> add(rules, row, rule(row)));
		Map<UUID, Map<Integer, LocalDate>> cutoffs = new HashMap<>();
		jdbc.sql("""
				SELECT s.* FROM statement_cutoffs s JOIN credit_accounts a ON a.id = s.account_id AND a.user_id = s.user_id
				WHERE a.user_id = :userId
				""")
			.param("userId", userId)
			.query((ResultSet row) -> {
				cutoffs.computeIfAbsent(row.getObject("account_id", UUID.class), id -> new HashMap<>())
					.put(row.getInt("period"), row.getObject("cutoff", LocalDate.class));
			});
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
				AND (CAST(:accountId AS UUID) IS NULL OR id = :accountId)
				ORDER BY created_at, id
				""")
			.param("userId", userId)
			.param("requestId", requestId)
			.param("accountId", accountId)
			.query((row, index) -> account(row, rules, cutoffs, cards))
			.list();
	}

	private CreditAccount account(ResultSet row, Map<UUID, List<CutoffRule>> rules,
			Map<UUID, Map<Integer, LocalDate>> cutoffs, Map<UUID, List<Card>> cards) throws SQLException {
		UUID id = row.getObject("id", UUID.class);
		return new CreditAccount(id, row.getInt("version"), Bank.valueOf(row.getString("bank")),
				new Alias(row.getString("alias")), row.getString("notification_ending"), row.getBigDecimal("spending_limit"),
				new PeriodSchedule(row.getObject("starts_on", LocalDate.class), rules.get(id),
						cutoffs.getOrDefault(id, Map.of()), calendar),
				row.getBoolean("archived"), cards.getOrDefault(id, List.of()));
	}

	private static CutoffRule rule(ResultSet row) throws SQLException {
		return new CutoffRule(row.getInt("from_period"), YearMonth.from(row.getObject("first_month", LocalDate.class)),
				new CutoffTerms(row.getInt("cutoff_day"), CutoffType.valueOf(row.getString("cutoff_type")),
						row.getInt("payment_days")));
	}

	private static Card card(ResultSet row) throws SQLException {
		String alias = row.getString("alias");
		return new Card(row.getObject("id", UUID.class), row.getString("ending"), CardType.valueOf(row.getString("type")),
				alias == null ? null : new Alias(alias), row.getBoolean("active"));
	}

	private static <T> void add(Map<UUID, List<T>> byAccount, ResultSet row, T value) throws SQLException {
		byAccount.computeIfAbsent(row.getObject("account_id", UUID.class), id -> new ArrayList<>()).add(value);
	}

}
