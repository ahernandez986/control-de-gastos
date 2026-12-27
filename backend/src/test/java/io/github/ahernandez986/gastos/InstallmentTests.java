package io.github.ahernandez986.gastos;

import static io.github.ahernandez986.gastos.TransactionEditTests.changes;
import static io.github.ahernandez986.gastos.TransactionTests.MERCHANT;
import static io.github.ahernandez986.gastos.TransactionTests.TRANSACTIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.nimbusds.jose.util.JSONObjectUtils;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Purchases in installments over HTTP, with a real database. The first periods of these accounts end on
 * 8 January, 10 February, 10 March and 9 April.
 */
class InstallmentTests extends CreditAccountApi {

	private static final String TODAY = "2026-12-23";

	private static final Instant SECOND_PERIOD = Instant.parse("2027-01-20T18:00:00Z");

	private static final Instant FOURTH_PERIOD = Instant.parse("2027-03-20T18:00:00Z");

	// The plan.

	@Test
	void aPurchaseIsSpreadOverMonths() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		Map<String, Object> purchase = buy(phone, account, 0, "12000.00", TODAY, null);
		assertThat(ok(get(phone, purchasePath(id(purchase))))).doesNotContainKey("installmentProgress");

		Map<String, Object> detail = ok(spread(phone, purchase, 1, 12));

		assertThat(transaction(detail)).containsEntry("installments", 12L)
			.containsEntry("amount", "12000.00")
			.containsEntry("counted", "1000.00")
			.containsEntry("version", 2L);
		assertThat(detail.get("installmentProgress"))
			.isEqualTo(Map.of("charged", 1L, "pending", "11000.00", "cancelled", 0L));
		assertThat(history(detail)).isEmpty();
		assertSpent(phone, account, 1, "1000.00");
		assertThat(ok(get(phone, purchasePath(id(purchase))))).isEqualTo(detail);
	}

	@Test
	void thePreviewHasEveryTermWithItsCents() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());

		List<Map<String, Object>> options = options(phone, buy(phone, account, 0, "1000.00", TODAY, null));

		assertThat(options).extracting(option -> option.get("months")).containsExactly(3L, 6L, 9L, 12L, 18L, 24L);
		assertThat(options.getFirst()).isEqualTo(Map.of("months", 3L, "amount", "333.33", "lastAmount", "333.34",
				"firstCutoff", "2027-01-08", "lastCutoff", "2027-03-10"));
		assertThat(options.get(1)).containsEntry("amount", "166.67").containsEntry("lastAmount", "166.65");
		assertThat(options.getLast()).containsEntry("lastCutoff", "2028-12-08");
		// In 6 months nothing would be left for the last one, and 12 installments of a cent are too much.
		assertThat(options(phone, buy(phone, account, 0, "0.10", TODAY, null)))
			.extracting(option -> option.get("months"))
			.containsExactly(3L, 9L);
	}

	/** Mandatory case of the specification. The 28th is a Sunday. */
	@Test
	void aCutoffOnDay31EndsBeforeInFebruary() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex().replace("\"cutoffDay\":10", "\"cutoffDay\":31"));

		assertThat(options(phone, buy(phone, account, 0, "900.00", TODAY, null)).getFirst())
			.containsEntry("firstCutoff", "2026-12-31")
			.containsEntry("lastCutoff", "2027-02-26");
	}

	@Test
	void theTermChangesWithoutDuplicatingInstallments() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "12000.00", TODAY, null);
		ok(spread(phone, purchase, 1, 12));

		ok(spread(phone, purchase, 2, 6));

		assertSpent(phone, account, 1, "2000.00");
		clock.stopAt(Instant.parse("2027-06-01T18:00:00Z"));
		phone = signIn();
		assertSpent(phone, account, 6, "2000.00");
		clock.stopAt(Instant.parse("2027-07-01T18:00:00Z"));
		phone = signIn();
		assertSpent(phone, account, 7, "0.00");
		assertThat(summary(phone, account)).doesNotContainKey("installments");
	}

	@Test
	void backToASinglePaymentTheWholeAmountCounts() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "12000.00", TODAY, null);
		ok(spread(phone, purchase, 1, 12));

		Map<String, Object> detail = ok(delete(phone, plan(purchase), 2));

		assertThat(detail).doesNotContainKey("installmentProgress");
		assertThat(transaction(detail)).doesNotContainKeys("installments", "counted").containsEntry("version", 3L);
		assertSpent(phone, account, 1, "12000.00");
	}

	@Test
	void theSameTermAgainChangesNothing() throws Exception {
		Phone phone = signIn();
		Map<String, Object> purchase = buy(phone, created(phone, banamex()), 0, "12000.00", TODAY, null);
		assertThat(transaction(ok(delete(phone, plan(purchase), 1)))).containsEntry("version", 1L);
		ok(spread(phone, purchase, 1, 12));

		assertThat(transaction(ok(spread(phone, purchase, 2, 12)))).containsEntry("version", 2L);

		assertProblem(spread(phone, purchase, 1, 6), 409, "/problems/transaction-changed");
		assertProblem(delete(phone, plan(purchase), 1), 409, "/problems/transaction-changed");
	}

	// The totals.

	@Test
	void everyScreenAddsUpTheSame() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		Map<String, Object> trip = buy(phone, account, 0, "1000.00", "2026-12-20", "TRAVEL");
		Map<String, Object> desk = buy(phone, account, 1, "600.00", "2026-12-21", "HOME");
		buy(phone, account, 1, "50.00", "2026-12-22", "HOME");
		ok(spread(phone, trip, 1, 3));
		ok(spread(phone, desk, 1, 6));
		// The purchases of another account are not mixed.
		Map<String, Object> other = created(phone, banamex());
		ok(spread(phone, buy(phone, other, 0, "2400.00", TODAY, null), 1, 24));
		assertSpent(phone, account, 1, "483.33");
		assertSpent(phone, other, 1, "100.00");

		clock.stopAt(FOURTH_PERIOD);
		phone = signIn();
		buy(phone, account, 0, "7.00", "2027-03-15", "TRAVEL");

		// The last installment of the trip was in the third period.
		assertSpent(phone, account, 2, "433.33");
		assertSpent(phone, account, 3, "433.34");
		assertSpent(phone, account, 4, "107.00");
		Map<String, Object> third = listed(phone, account, "&period=3");
		assertThat(third).containsEntry("count", 0L).containsEntry("transactions", List.of());
		assertThat(earlier(third)).extracting(row -> row.get("number"), row -> row.get("amount"), InstallmentTests::purchaseId)
			.containsExactly(tuple(3L, "100.00", id(desk)),
					tuple(3L, "333.34", id(trip)));
		assertThat(earlier(listed(phone, account, "&period=1"))).isEmpty();
		Map<String, Object> first = listed(phone, account, "&period=1");
		assertThat(transactions(first)).extracting(row -> row.get("counted")).containsExactly(null, "100.00", "333.33");
	}

	@Test
	void theFiltersAlsoChooseTheInstallments() throws Exception {
		Map<String, Object> account = created(signIn(), twoCards());
		Phone phone = signIn();
		ok(spread(phone, buy(phone, account, 0, "900.00", TODAY, "TRAVEL"), 1, 9));
		ok(spread(phone, buy(phone, account, 1, "600.00", TODAY, null), 1, 6));
		clock.stopAt(SECOND_PERIOD);
		phone = signIn();
		buy(phone, account, 0, "5.00", "2027-01-19", "TRAVEL");

		for (String filter : List.of("&cardId=" + cardId(account, 0), "&category=TRAVEL")) {
			Map<String, Object> list = listed(phone, account, filter);
			assertThat(list).containsEntry("spent", "205.00").containsEntry("total", "105.00").containsEntry("count", 1L);
			assertThat(earlier(list)).extracting(row -> row.get("amount")).containsExactly("100.00");
		}
		Map<String, Object> without = listed(phone, account, "&category=NONE");
		assertThat(without).containsEntry("total", "100.00").containsEntry("count", 0L);
		assertThat(earlier(without)).hasSize(1);
	}

	@Test
	void theSummaryTellsWhatIsLeft() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		assertThat(summary(phone, account)).doesNotContainKey("installments");
		ok(spread(phone, buy(phone, account, 0, "1000.00", "2026-12-20", "TRAVEL"), 1, 3));
		ok(spread(phone, buy(phone, account, 1, "1200.00", TODAY, null), 1, 12));

		Map<String, Object> summary = summary(phone, account);

		assertThat(summary.get("installments")).isEqualTo(Map.of("spent", "433.33", "pending", "1766.67", "active", 2L));
		assertThat(summary.get("byCard")).isEqualTo(List.of(Map.of("cardId", cardId(account, 0), "spent", "333.33"),
				Map.of("cardId", cardId(account, 1), "spent", "100.00")));
		assertThat(summary.get("topCategories"))
			.isEqualTo(List.of(Map.of("category", "TRAVEL", "spent", "333.33", "percent", 77L),
					Map.of("spent", "100.00", "percent", 23L)));
		clock.stopAt(FOURTH_PERIOD);
		assertThat(summary(signIn(), account).get("installments"))
			.isEqualTo(Map.of("spent", "100.00", "pending", "800.00", "active", 1L));
	}

	@Test
	void onlyTheInstallmentUsesTheLimitAndIsToBePaid() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banorte());
		HttpResponse<String> bought = post(phone, TRANSACTIONS, purchase(account, null).replace("142.00", "15000.00"));
		ok(spread(phone, JSONObjectUtils.parse(bought.body()), 1, 6));

		assertThat(summary(phone, account)).containsEntry("limit",
				Map.of("amount", "15000.00", "percent", 16L, "difference", "12500.00", "state", "UNDER"));
		clock.stopAt(SECOND_PERIOD);
		assertThat(pendingPayments(summary(signIn(), account))).singleElement()
			.satisfies(payment -> assertThat(payment).containsEntry("spent", "2500.00"));
	}

	// The period.

	@Test
	void theInstallmentsFollowAMovedPurchase() throws Exception {
		Map<String, Object> account = created(signIn(), banamex());
		clock.stopAt(SECOND_PERIOD);
		Phone phone = signIn();
		Map<String, Object> purchase = buy(phone, account, 0, "900.00", "2027-01-08", null);
		ok(spread(phone, purchase, 1, 3));
		ok(put(phone, path(account) + "/periods/1/cutoff", "{\"version\":1,\"cutoff\":\"2027-01-08\"}"));
		assertSpent(phone, account, 1, "300.00");

		Map<String, Object> moved = ok(put(phone, purchasePath(id(purchase)) + "/period", "{\"version\":2,\"moved\":true}"));

		assertThat(transaction(moved)).containsEntry("installments", 3L);
		assertThat(moved.get("installmentProgress"))
			.isEqualTo(Map.of("charged", 1L, "pending", "600.00", "cancelled", 0L));
		assertSpent(phone, account, 1, "0.00");
		assertSpent(phone, account, 2, "300.00");
		clock.stopAt(Instant.parse("2027-04-01T18:00:00Z"));
		assertSpent(signIn(), account, 4, "300.00");
	}

	@Test
	void theInstallmentsFollowAConfirmedCutoff() throws Exception {
		Map<String, Object> account = created(signIn(), banamex());
		clock.stopAt(SECOND_PERIOD);
		Phone phone = signIn();
		ok(spread(phone, buy(phone, account, 0, "900.00", "2027-01-08", null), 1, 3));
		assertSpent(phone, account, 2, "300.00");

		ok(put(phone, path(account) + "/periods/1/cutoff", "{\"version\":1,\"cutoff\":\"2027-01-07\"}"));

		assertSpent(phone, account, 1, "0.00");
		assertSpent(phone, account, 2, "300.00");
		assertThat(earlier(listed(phone, account, ""))).isEmpty();
	}

	// The edits.

	@Test
	void anEditKeepsTheTermAndCalculatesAgain() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "12000.00", TODAY, null);
		ok(spread(phone, purchase, 1, 12));

		ok(edit(phone, purchase, 2, account, "2400.00"));

		assertSpent(phone, account, 1, "200.00");
		assertProblem(edit(phone, purchase, 3, account, "0.10"), 409, "/problems/installments-too-small");
		assertProblem(spread(phone, buy(phone, account, 0, "0.10", TODAY, null), 1, 24), 409,
				"/problems/installments-too-small");
	}

	/** The owner decided it: someone may record many purchases in installments on the first day. */
	@Test
	void theTermDoesNotCountForTheMaximumOfEdits() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "12000.00", TODAY, null);
		for (int version = 1; version <= 16; version++) {
			ok(spread(phone, purchase, version, version % 2 == 0 ? 6 : 12));
		}

		assertThat(history(ok(edit(phone, purchase, 17, account, "10.00")))).hasSize(1);
	}

	@Test
	void anArchivedAccountCanStillChangeItsTerms() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "12000.00", TODAY, null);
		ok(put(phone, path(account) + "/archived", "{\"version\":1,\"archived\":true}"));

		ok(spread(phone, purchase, 1, 12));
	}

	// The refunds.

	@Test
	void aPartialRefundIsLikeAnyOther() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "12000.00", TODAY, null);
		ok(spread(phone, purchase, 1, 12));

		Map<String, Object> refund = refunded(phone, account, purchase, "400.00", TODAY);

		assertSpent(phone, account, 1, "600.00");
		assertThat(ok(get(phone, purchasePath(id(purchase)))).get("installmentProgress"))
			.isEqualTo(Map.of("charged", 1L, "pending", "11000.00", "cancelled", 0L));
		Map<String, Object> detail = ok(get(phone, purchasePath(id(refund))));
		assertThat(transaction(detail)).containsEntry("counted", "-400.00").doesNotContainKey("installments");
		assertThat(detail.get("purchase")).asInstanceOf(InstanceOfAssertFactories.MAP).containsEntry("counted", "1000.00");
		assertThat(detail).doesNotContainKeys("installmentOptions", "installmentProgress");
		clock.stopAt(SECOND_PERIOD);
		assertSpent(signIn(), account, 2, "1000.00");
	}

	/** Mandatory case of the specification. */
	@Test
	void aTotalRefundAfterThreeInstallmentsCancelsNineAndCreditsThree() throws Exception {
		Phone before = signIn();
		Map<String, Object> account = created(before, banamex());
		Map<String, Object> purchase = buy(before, account, 0, "12000.00", TODAY, "HOME");
		ok(spread(before, purchase, 1, 12));
		clock.stopAt(FOURTH_PERIOD);
		Phone phone = signIn();
		assertSpent(phone, account, 4, "1000.00");

		Map<String, Object> refund = refunded(phone, account, purchase, "12000.00", "2027-03-20");

		assertSpent(phone, account, 3, "1000.00");
		assertSpent(phone, account, 4, "-3000.00");
		assertThat(ok(get(phone, purchasePath(id(purchase)))).get("installmentProgress"))
			.isEqualTo(Map.of("charged", 3L, "pending", "0.00", "cancelled", 9L));
		assertThat((List<?>) ok(get(phone, purchasePath(id(purchase)))).get("refunds")).singleElement()
			.asInstanceOf(InstanceOfAssertFactories.MAP)
			.containsEntry("amount", "12000.00")
			.containsEntry("counted", "-3000.00");
		assertThat(transactions(listed(phone, account, "")))
			.singleElement()
			.satisfies(row -> assertThat(row).containsEntry("amount", "12000.00").containsEntry("counted", "-3000.00"));
		assertThat(earlier(listed(phone, account, ""))).isEmpty();
		assertThat(summary(phone, account)).doesNotContainKey("installments");
		// Without the refund, the installments come back.
		assertThat(delete(phone, purchasePath(id(refund)), 1).statusCode()).isEqualTo(204);
		assertSpent(phone, account, 4, "1000.00");
	}

	@Test
	void aTotalRefundInTheSamePeriodLeavesNothing() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "1000.00", TODAY, null);
		ok(spread(phone, purchase, 1, 3));
		refunded(phone, account, purchase, "400.00", TODAY);
		assertSpent(phone, account, 1, "-66.67");

		refunded(phone, account, purchase, "600.00", TODAY);

		assertSpent(phone, account, 1, "0.00");
		clock.stopAt(SECOND_PERIOD);
		assertSpent(signIn(), account, 2, "0.00");
	}

	/** Two installments were charged when the second one arrives, 600 pesos, and 400 were given back before. */
	@Test
	void refundsInSeveralPeriodsAlsoEndUpInZero() throws Exception {
		Phone before = signIn();
		Map<String, Object> account = created(before, twoCards());
		Map<String, Object> purchase = buy(before, account, 0, "900.00", TODAY, "HOME");
		ok(spread(before, purchase, 1, 3));
		refunded(before, account, purchase, "400.00", TODAY);
		clock.stopAt(Instant.parse("2027-03-01T18:00:00Z"));
		Phone phone = signIn();
		// To the other card, which has nothing else.
		HttpResponse<String> last = post(phone, TRANSACTIONS,
				RefundTests.refund(purchase.get("id"), account.get("id"), cardId(account, 1), "500.00", "2027-03-01"));

		assertThat(last.statusCode()).as(last.body()).isEqualTo(201);
		assertSpent(phone, account, 1, "-100.00");
		assertSpent(phone, account, 2, "300.00");
		assertSpent(phone, account, 3, "-200.00");
		assertThat(listed(phone, account, "&cardId=" + cardId(account, 1))).containsEntry("total", "-200.00");
		assertThat(listed(phone, account, "&cardId=" + cardId(account, 0))).containsEntry("total", "0.00")
			.containsEntry("spent", "-200.00");
		assertThat(listed(phone, account, "&category=HOME")).containsEntry("total", "-200.00");
		// The purchase is no longer refunded whole, so its installments come back.
		ok(edit(phone, purchase, 2, account, "1200.00"));
		assertSpent(phone, account, 3, "-100.00");
	}

	/** The one that completes the purchase is the last one by period, not by date. */
	@Test
	void aRefundMovedByHandCountsAfterTheOthers() throws Exception {
		Map<String, Object> account = created(signIn(), banamex());
		clock.stopAt(SECOND_PERIOD);
		Phone phone = signIn();
		Map<String, Object> purchase = buy(phone, account, 0, "900.00", TODAY, null);
		ok(spread(phone, purchase, 1, 3));
		Map<String, Object> moved = refunded(phone, account, purchase, "400.00", "2027-01-07");
		refunded(phone, account, purchase, "500.00", "2027-01-08");
		ok(put(phone, path(account) + "/periods/1/cutoff", "{\"version\":1,\"cutoff\":\"2027-01-08\"}"));
		assertSpent(phone, account, 1, "0.00");

		ok(put(phone, purchasePath(id(moved)) + "/period", "{\"version\":1,\"moved\":true}"));

		assertSpent(phone, account, 1, "-200.00");
		assertSpent(phone, account, 2, "200.00");
	}

	// The other screens.

	@Test
	void theFirstPageHasTheEarlierInstallments() throws Exception {
		Map<String, Object> account = created(signIn(), banamex());
		Phone phone = signIn();
		ok(spread(phone, buy(phone, account, 0, "900.00", TODAY, null), 1, 3));
		clock.stopAt(SECOND_PERIOD);
		phone = signIn();
		buy(phone, account, 0, "1.00", "2027-01-15", null);
		jdbc.update("""
				INSERT INTO transactions (id, user_id, request_id, account_id, card_id, amount, merchant, date, created_at)
				SELECT gen_random_uuid(), user_id, gen_random_uuid(), account_id, card_id, amount, merchant, date, created_at
				FROM transactions, generate_series(1, 100) WHERE installments IS NULL""");

		Map<String, Object> first = listed(phone, account, "");
		Map<String, Object> second = listed(phone, account, "&cursor=" + first.get("nextCursor"));

		assertThat(transactions(first)).hasSize(100);
		assertThat(earlier(first)).hasSize(1);
		assertThat(transactions(second)).hasSize(1);
		assertThat(earlier(second)).isEmpty();
		assertThat(List.of(first, second)).allSatisfy(
				page -> assertThat(page).containsEntry("spent", "401.00").containsEntry("count", 101L));
	}

	@Test
	void aPurchaseTakesItsTermToAnotherAccount() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> other = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "900.00", TODAY, null);
		ok(spread(phone, purchase, 1, 3));

		assertThat(transaction(ok(edit(phone, purchase, 2, other, "900.00")))).containsEntry("installments", 3L);

		assertSpent(phone, account, 1, "0.00");
		assertSpent(phone, other, 1, "300.00");
	}

	// What is rejected.

	@ParameterizedTest
	@ValueSource(strings = { "{\"version\":1,\"months\":0}", "{\"version\":1,\"months\":5}", "{\"version\":1}",
			"{\"months\":3}", "{\"version\":1,\"months\":\"4111111111111111\"}", "{}" })
	void onlyTheDecidedTermsAreAccepted(String body, CapturedOutput output) throws Exception {
		Phone phone = signIn();
		Map<String, Object> purchase = buy(phone, created(phone, banamex()), 0, "12000.00", TODAY, null);

		HttpResponse<String> response = put(phone, plan(purchase), body);

		assertThat(response.statusCode()).isEqualTo(400);
		assertThat(response.body() + output).doesNotContain("4111111111111111");
		assertThat(transaction(ok(get(phone, purchasePath(id(purchase)))))).containsEntry("version", 1L);
	}

	@Test
	void aRefundHasNoInstallments() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> refund = refunded(phone, account, null, "900.00", TODAY);

		assertThat(spread(phone, refund, 1, 3).statusCode()).isEqualTo(400);
		assertThat(delete(phone, plan(refund), 1).statusCode()).isEqualTo(400);
		assertThatThrownBy(() -> jdbc.update("UPDATE transactions SET installments = 3"))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void theDatabaseOnlyKnowsTheDecidedTerms() throws Exception {
		Phone phone = signIn();
		buy(phone, created(phone, banamex()), 0, "900.00", TODAY, null);

		assertThatThrownBy(() -> jdbc.update("UPDATE transactions SET installments = 5"))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void simultaneousChangesDoNotOverwriteEachOther() throws Exception {
		Phone phone = signIn();
		Map<String, Object> purchase = buy(phone, created(phone, banamex()), 0, "12000.00", TODAY, null);

		assertThat(inOrder(phone, () -> spread(phone, purchase, 1, 3), () -> spread(phone, purchase, 1, 6)))
			.containsExactlyInAnyOrder(200, 409);
	}

	/** The list, the summary and, for the open period, the accounts. Its categories and cards add up to the same. */
	private void assertSpent(Phone phone, Map<String, Object> account, int period, String spent) throws Exception {
		Map<String, Object> list = listed(phone, account, "&period=" + period);
		assertThat(list).containsEntry("spent", spent).containsEntry("total", spent);
		BigDecimal rows = transactions(list).stream()
			.map(row -> row.containsKey("counted") ? new BigDecimal((String) row.get("counted"))
					: new BigDecimal((String) row.get("amount")))
			.reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal earlier = earlier(list).stream()
			.map(row -> new BigDecimal((String) row.get("amount")))
			.reduce(BigDecimal.ZERO, BigDecimal::add);
		assertThat(rows.add(earlier)).as("what the person sees").isEqualByComparingTo(spent);
		Map<String, Object> summary = summary(phone, account);
		if (((Map<?, ?>) summary.get("period")).get("number").equals((long) period)) {
			assertThat(summary).containsEntry("spent", spent);
			assertThat(accounts(list(phone))).filteredOn(found -> found.get("id").equals(account.get("id")))
				.singleElement()
				.satisfies(found -> assertThat(found).containsEntry("spent", spent));
		}
	}

	private Map<String, Object> summary(Phone phone, Map<String, Object> account) throws Exception {
		return ok(get(phone, path(account) + "/summary"));
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> pendingPayments(Map<String, Object> summary) {
		return (List<Map<String, Object>>) summary.get("pendingPayments");
	}

	@SuppressWarnings("unchecked")
	private List<Map<String, Object>> options(Phone phone, Map<String, Object> purchase) throws Exception {
		return (List<Map<String, Object>>) ok(get(phone, purchasePath(id(purchase)))).get("installmentOptions");
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> earlier(Map<String, Object> list) {
		return (List<Map<String, Object>>) list.get("earlierInstallments");
	}

	private static Object purchaseId(Map<String, Object> row) {
		return ((Map<?, ?>) row.get("purchase")).get("id");
	}

	private static String plan(Map<String, Object> purchase) {
		return purchasePath(id(purchase)) + "/installment-plan";
	}

	private HttpResponse<String> spread(Phone phone, Map<String, Object> purchase, int version, int months)
			throws Exception {
		return put(phone, plan(purchase), "{\"version\":%d,\"months\":%d}".formatted(version, months));
	}

	private HttpResponse<String> edit(Phone phone, Map<String, Object> purchase, int version,
			Map<String, Object> account, String amount) throws Exception {
		return put(phone, purchasePath(id(purchase)),
				changes(version, account.get("id"), cardId(account, 0), amount, MERCHANT, TODAY));
	}

	private Map<String, Object> refunded(Phone phone, Map<String, Object> account, Map<String, Object> purchase,
			String amount, String date) throws Exception {
		HttpResponse<String> response = post(phone, TRANSACTIONS, RefundTests
			.refund(purchase == null ? null : purchase.get("id"), account.get("id"), cardId(account, 0), amount, date));
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return JSONObjectUtils.parse(response.body());
	}

}
