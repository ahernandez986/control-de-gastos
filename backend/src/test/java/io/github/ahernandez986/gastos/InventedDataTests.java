package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.DemoData;
import io.github.ahernandez986.gastos.cards.AccountOutlook;
import io.github.ahernandez986.gastos.cards.AccountOutlook.Outlook;
import io.github.ahernandez986.gastos.cards.AccountOutlook.Period;
import io.github.ahernandez986.gastos.cards.TransactionHistory;
import io.github.ahernandez986.gastos.cards.domain.BusinessCalendar;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * What a demo starts with, on every day of the two years whose holidays are known: weekends, holidays and
 * short months move the cutoffs, and nobody can start a demo if one of those days fails.
 */
class InventedDataTests extends CreditAccountApi {

	private static final ZoneId MEXICO = ZoneId.of("America/Mexico_City");

	@Autowired
	DemoData data;

	@Autowired
	AccountOutlook outlooks;

	@Autowired
	TransactionHistory history;

	@Autowired
	BusinessCalendar calendar;

	/** In one transaction that never commits. */
	@ParameterizedTest
	@ValueSource(ints = { 2026, 2027 })
	void itIsCompleteOnEveryDay(int year) {
		transaction.executeWithoutResult(status -> {
			status.setRollbackOnly();
			LocalDate.of(year, 1, 1).datesUntil(LocalDate.of(year + 1, 1, 1)).forEach(this::check);
		});
	}

	private void check(LocalDate today) {
		UUID user = UUID.randomUUID();
		data.fill(user, today.atTime(LocalTime.NOON).atZone(MEXICO).toInstant());

		List<Row> rows = jdbc.query("""
				SELECT a.id, a.bank, t.date, t.type, CASE t.type WHEN 'REFUND' THEN -t.amount ELSE t.amount END AS amount,
				       t.installments
				FROM transactions t JOIN credit_accounts a ON a.id = t.account_id AND a.user_id = t.user_id
				JOIN cards c ON c.id = t.card_id AND c.account_id = a.id
				WHERE t.user_id = ? AND t.date BETWEEN a.starts_on AND ?""",
				(row, index) -> new Row(row.getObject("id", UUID.class), row.getString("bank"),
						row.getObject("date", LocalDate.class), row.getString("type"), row.getBigDecimal("amount"),
						row.getObject("installments", Integer.class)),
				user, today);
		assertThat(rows).as("%s: in its account, with its card and not in the future", today).hasSize(26);

		List<Row> banamex = rows.stream().filter(row -> row.bank().equals("BANAMEX")).toList();
		Outlook nearLimit = outlook(user, banamex, today);
		assertThat(nearLimit.spendingLimit()).isEqualByComparingTo("8000");
		assertThat(spent(banamex, nearLimit.open())).as("%s: without the installment", today)
			.isEqualByComparingTo("5491");
		TransactionHistory.Days open = new TransactionHistory.Days(banamex.getFirst().account(),
				nearLimit.open().number(), nearLimit.open().start(), nearLimit.open().cutoff(), nearLimit.calendar());
		assertThat(history.activityOf(user, List.of(open)).spent().get(open.accountId()))
			.as("%s: what the app shows, 78 percent", today)
			.isEqualByComparingTo("6240");
		assertThat(today).as("%s: nothing else to warn about", today).isBefore(nearLimit.nearCutoffFrom());
		assertThat(in(banamex, nearLimit.open())).as("%s: the refund", today)
			.extracting(Row::type)
			.containsOnlyOnce("REFUND");
		assertThat(banamex.size() - in(banamex, nearLimit.open()).size()).as("%s: the previous period", today)
			.isEqualTo(7);
		// The second of its six installments is in the open period, only if the purchase is in the previous one.
		assertThat(rows).filteredOn(row -> row.installments() != null).singleElement().satisfies(purchase -> {
			assertThat(banamex).as("%s", today).contains(purchase);
			assertThat(in(banamex, nearLimit.open())).as("%s: the previous period", today).doesNotContain(purchase);
			assertThat(purchase.amount()).isEqualByComparingTo("4494");
			assertThat(purchase.installments()).isEqualTo(6);
		});

		List<Row> banorte = rows.stream().filter(row -> row.bank().equals("BANORTE")).toList();
		Outlook toPay = outlook(user, banorte, today);
		assertThat(spent(banorte, toPay.open())).as("%s: this period", today).isEqualByComparingTo("2344");
		assertThat(toPay.unpaid()).as("%s: a payment", today).singleElement().satisfies(period -> {
			assertThat(period.paymentDue()).as("%s", today).isEqualTo(calendar.sameOrNext(today.plusDays(1)));
			assertThat(spent(banorte, period)).as("%s: what to pay", today).isEqualByComparingTo("4150.50");
		});
		for (Outlook account : List.of(nearLimit, toPay)) {
			assertThat(account.open().number()).as("%s: there is a previous period", today).isEqualTo(2);
		}
	}

	private record Row(UUID account, String bank, LocalDate date, String type, BigDecimal amount,
			Integer installments) {
	}

	private Outlook outlook(UUID user, List<Row> rows, LocalDate today) {
		return outlooks.find(user, rows.getFirst().account(), today).orElseThrow();
	}

	private static List<Row> in(List<Row> rows, Period period) {
		return rows.stream()
			.filter(row -> !row.date().isBefore(period.start()) && !row.date().isAfter(period.cutoff()))
			.toList();
	}

	private static BigDecimal spent(List<Row> rows, Period period) {
		return in(rows, period).stream().map(Row::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	/** Late in the evening it is already the next day in UTC. */
	@Test
	void theDayIsTheOneOfMexicoCity() {
		transaction.executeWithoutResult(status -> {
			status.setRollbackOnly();
			UUID user = UUID.randomUUID();
			data.fill(user, Instant.parse("2026-12-24T05:59:59Z"));

			assertThat(jdbc.queryForObject("SELECT max(date) FROM transactions WHERE user_id = ?", LocalDate.class, user))
				.isEqualTo("2026-12-23");
		});
	}

}
