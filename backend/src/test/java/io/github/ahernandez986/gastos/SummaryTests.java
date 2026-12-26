package io.github.ahernandez986.gastos;

import static io.github.ahernandez986.gastos.TransactionTests.TRANSACTIONS;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.nimbusds.jose.util.JSONObjectUtils;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import io.github.ahernandez986.gastos.auth.adapter.FakeGoogle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * What the home screen shows of an account. The first period of these accounts ends on Friday 8 January and
 * is paid on 2 February; the second one ends on Wednesday 10 February.
 */
@ExtendWith(OutputCaptureExtension.class)
class SummaryTests extends CreditAccountApi {

	@Test
	void aNewAccountHasNothingToTell() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());

		Map<String, Object> summary = summary(phone, account);

		assertThat(summary).containsEntry("today", "2026-12-23")
			.containsEntry("daysToCutoff", 16L)
			.containsEntry("period", period(account))
			.containsEntry("spent", "0.00")
			.containsEntry("byCard", List.of())
			.containsEntry("topCategories", List.of())
			.containsEntry("latest", List.of())
			.containsEntry("nearCutoff", Map.of("count", 0L, "transactions", List.of()))
			.containsEntry("pendingPayments", List.of());
	}

	@Test
	void theSpendingIsSplitByCardAndCategoryLikeInTheOtherScreens() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		Map<String, Object> refunded = buy(phone, account, 0, "100.00", "2026-12-20", "HEALTH");
		Map<String, Object> second = buy(phone, account, 1, "70.00", "2026-12-21", "TRAVEL");
		Map<String, Object> third = buy(phone, account, 1, "20.00", "2026-12-22", null);
		buy(phone, account, 0, "1.00", "2026-12-12", "HOME");
		// Counts in the category of its purchase, and with its own card.
		HttpResponse<String> refund = post(phone, TRANSACTIONS,
				RefundTests.refund(id(refunded), account.get("id"), cardId(account, 0), "91.00", "2026-12-23"));
		assertThat(refund.statusCode()).as(refund.body()).isEqualTo(201);
		Map<String, Object> other = created(phone, banamex());
		buy(phone, other, 0, "500.00", "2026-12-23", "TRAVEL");

		Map<String, Object> summary = summary(phone, account);

		assertThat(summary).containsEntry("spent", "100.00")
			.containsEntry("byCard", List.of(Map.of("cardId", cardId(account, 1), "spent", "90.00"),
					Map.of("cardId", cardId(account, 0), "spent", "10.00")))
			.containsEntry("topCategories", List.of(Map.of("category", "TRAVEL", "spent", "70.00", "percent", 70L),
					Map.of("spent", "20.00", "percent", 20L),
					Map.of("category", "HEALTH", "spent", "9.00", "percent", 9L)));
		assertThat(ids(summary.get("latest")))
			.containsExactly(id(JSONObjectUtils.parse(refund.body())), id(third), id(second));
		assertThat(listed(phone, account, "")).containsEntry("spent", summary.get("spent"));
		assertThat(accounts(list(phone))).filteredOn(found -> found.get("id").equals(account.get("id")))
			.singleElement()
			.satisfies(found -> assertThat(found).containsEntry("spent", summary.get("spent")));
	}

	@Test
	void whatBanorteRecordsWithoutACardIsApart() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banorte());
		bought(phone, account, null);

		assertThat(summary(phone, account)).containsEntry("byCard", List.of(Map.of("spent", "142.00")));
	}

	/** The limit is 15,000 pesos. */
	@ParameterizedTest
	@CsvSource({ "11998.50, 79, 3001.50, UNDER", "12000.00, 80, 3000.00, NEAR", "15000.00, 100, 0.00, REACHED",
			"15001.50, 100, 1.50, EXCEEDED" })
	void itTellsHowCloseTheLimitIs(String spent, long percent, String difference, String state) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banorte().replace("[]", "[{\"ending\":\"1111\",\"type\":\"PHYSICAL\"}]"));
		buy(phone, account, 0, spent, "2026-12-23", null);

		assertThat(summary(phone, account)).containsEntry("limit",
				Map.of("amount", "15000.00", "percent", percent, "difference", difference, "state", state));
	}

	@Test
	void aBalanceInFavorUsesNothingOfTheLimit() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banorte());
		assertThat(post(phone, TRANSACTIONS,
				RefundTests.refund(null, account.get("id"), null, "250.00", "2026-12-23")).statusCode()).isEqualTo(201);

		assertThat(summary(phone, account)).containsEntry("spent", "-250.00")
			.containsEntry("topCategories", List.of())
			.containsEntry("limit",
					Map.of("amount", "15000.00", "percent", 0L, "difference", "15250.00", "state", "UNDER"));
	}

	@Test
	void withoutALimitThereIsNothingAboutIt() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banorte().replace("\"spendingLimit\":\"15000.00\",", ""));

		assertThat(summary(phone, account)).doesNotContainKey("limit");
	}

	/** The last 3 business days are the 6th, the 7th and the 8th. */
	@Test
	void theLastBusinessDaysMayBeChargedInTheNextPeriod() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		clock.stopAt(Instant.parse("2027-01-05T18:00:00Z"));
		phone = signIn();
		buy(phone, account, 0, "1.00", "2027-01-05", null);
		assertThat(near(summary(phone, account))).containsEntry("count", 0L);

		clock.stopAt(Instant.parse("2027-01-06T18:00:00Z"));
		phone = signIn();
		Map<String, Object> first = buy(phone, account, 0, "1.00", "2027-01-06", null);
		assertThat(near(summary(phone, account))).containsEntry("count", 1L);

		clock.stopAt(Instant.parse("2027-01-08T18:00:00Z"));
		phone = signIn();
		Map<String, Object> last = buy(phone, account, 0, "1.00", "2027-01-08", null);
		Map<String, Object> summary = summary(phone, account);

		assertThat(summary).containsEntry("daysToCutoff", 0L);
		assertThat(near(summary)).containsEntry("count", 2L);
		assertThat(ids(near(summary).get("transactions"))).containsExactly(id(last), id(first));

		for (int i = 0; i < 9; i++) {
			buy(phone, account, 0, "1.00", "2027-01-07", null);
		}
		assertThat(near(summary(phone, account))).containsEntry("count", 11L);
		assertThat(ids(near(summary(phone, account)).get("transactions"))).hasSize(10);
	}

	/** Even if their rows were in this account. */
	@Test
	void nothingOfAnotherPersonCounts() throws Exception {
		Map<String, Object> account = created(signIn(), banamex());
		LoginFlow.Phone other = app().signIn(LoginFlow.person("100000000000000000002", FakeGoogle.EMAIL), "iPhone 14");
		Map<String, Object> theirs = created(other, banamex());
		clock.stopAt(Instant.parse("2027-01-08T18:00:00Z"));
		Phone phone = signIn();
		other = app().signIn(LoginFlow.person("100000000000000000002", FakeGoogle.EMAIL), "iPhone 14");
		buy(other, theirs, 0, "99.00", "2027-01-08", null);
		Map<String, Object> own = buy(phone, account, 0, "1.00", "2027-01-08", null);
		jdbc.update("UPDATE transactions SET account_id = ?", UUID.fromString((String) account.get("id")));

		Map<String, Object> summary = summary(phone, account);

		assertThat(summary).containsEntry("spent", "1.00");
		assertThat(near(summary)).containsEntry("count", 1L);
		assertThat(ids(near(summary).get("transactions"))).containsExactly(id(own));
		assertThat(ids(summary.get("latest"))).containsExactly(id(own));
	}

	@Test
	void thePaymentOfThePreviousPeriodStaysUntilItsDate() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		buy(phone, account, 0, "300.00", "2026-12-23", null);
		assertThat(pending(summary(phone, account))).isEmpty();
		clock.stopAt(Instant.parse("2027-01-09T18:00:00Z"));
		phone = signIn();
		buy(phone, account, 0, "7.00", "2027-01-09", null);

		Map<String, Object> summary = summary(phone, account);

		assertThat(summary).containsEntry("spent", "7.00");
		assertThat(pending(summary)).singleElement()
			.isEqualTo(Map.of("period", period(account), "spent", "300.00", "daysToPayment", 24L));

		clock.stopAt(Instant.parse("2027-02-02T18:00:00Z"));
		phone = signIn();
		assertThat(pending(summary(phone, account))).singleElement()
			.satisfies(payment -> assertThat(payment).containsEntry("daysToPayment", 0L));

		// Still the 2nd in UTC-6, and already the 3rd in the next minute.
		clock.stopAt(Instant.parse("2027-02-03T05:59:00Z"));
		assertThat(pending(summary(signIn(), account))).hasSize(1);
		clock.stopAt(Instant.parse("2027-02-03T06:00:00Z"));
		assertThat(pending(summary(signIn(), account))).isEmpty();
	}

	/** With 60 days to pay, two of them wait at once. */
	@Test
	void severalPaymentsCanWait() throws Exception {
		Map<String, Object> account = created(signIn(), banamex().replace("\"paymentDays\":20", "\"paymentDays\":60"));
		clock.stopAt(Instant.parse("2027-02-15T18:00:00Z"));
		Phone phone = signIn();
		buy(phone, account, 0, "1.00", "2027-01-08", null);
		buy(phone, account, 0, "2.00", "2027-01-09", null);

		assertThat(pending(summary(phone, account))).extracting(payment -> payment.get("spent"))
			.containsExactly("1.00", "2.00");
	}

	/** It counts where the person put it, and no longer says that it could move. */
	@Test
	void aPurchaseMovedByHandCountsInItsNewPeriod() throws Exception {
		Map<String, Object> account = created(signIn(), banamex());
		clock.stopAt(Instant.parse("2027-01-11T18:00:00Z"));
		Phone phone = signIn();
		Map<String, Object> moved = buy(phone, account, 0, "40.00", "2027-01-08", null);
		buy(phone, account, 0, "5.00", "2027-01-07", null);
		ok(put(phone, path(account) + "/periods/1/cutoff", "{\"version\":1,\"cutoff\":\"2027-01-08\"}"));
		ok(put(phone, purchasePath(id(moved)) + "/period", "{\"version\":1,\"moved\":true}"));

		Map<String, Object> summary = summary(phone, account);

		assertThat(summary).containsEntry("spent", "40.00");
		assertThat(ids(summary.get("latest"))).containsExactly(id(moved));
		assertThat(near(summary)).containsEntry("count", 0L);
		assertThat(pending(summary)).singleElement()
			.satisfies(payment -> assertThat(payment).containsEntry("spent", "5.00"));
	}

	@Test
	void anInvalidAccountIsNotRepeated(CapturedOutput output) throws Exception {
		Phone phone = signIn();

		HttpResponse<String> invalid = get(phone, PATH + "/4111111111111111/summary");

		assertThat(invalid.statusCode()).isEqualTo(400);
		assertThat(JSONObjectUtils.parse(invalid.body())).doesNotContainKey("detail");
		assertThat(output).doesNotContain("4111111111111111");
		assertThat(get(phone, PATH + "/" + UUID.randomUUID() + "/summary").statusCode()).isEqualTo(404);
	}

	private Map<String, Object> summary(Phone phone, Map<String, Object> account) throws Exception {
		return ok(get(phone, path(account) + "/summary"));
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> near(Map<String, Object> summary) {
		return (Map<String, Object>) summary.get("nearCutoff");
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> pending(Map<String, Object> summary) {
		return (List<Map<String, Object>>) summary.get("pendingPayments");
	}

	@SuppressWarnings("unchecked")
	private static List<String> ids(Object transactions) {
		return ((List<Map<String, Object>>) transactions).stream().map(CreditAccountApi::id).toList();
	}

}
