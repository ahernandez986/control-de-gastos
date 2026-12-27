package io.github.ahernandez986.gastos;

import static io.github.ahernandez986.gastos.TransactionEditTests.changes;
import static io.github.ahernandez986.gastos.TransactionTests.MERCHANT;
import static io.github.ahernandez986.gastos.TransactionTests.TRANSACTIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.nimbusds.jose.util.JSONObjectUtils;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.dao.DataIntegrityViolationException;

/** Refunds over HTTP, alone or with their purchase, with a real database. */
class RefundTests extends CreditAccountApi {

	private static final String TODAY = "2026-12-23";

	private static final String YESTERDAY = "2026-12-22";

	private static final String EXCEEDS = "/problems/refund-exceeds-purchase";

	private static final String BEFORE = "/problems/refund-before-purchase";

	private static final String HAS_REFUNDS = "/problems/purchase-has-refunds";

	/** Without a purchase if it is null. */
	static String refund(Object purchaseId, Object accountId, Object cardId, String amount, String date) {
		return TransactionTests.purchase(UUID.randomUUID(), accountId, cardId, date)
			.replace("142.00", amount)
			.replace("}", ",\"type\":\"REFUND\"" + (purchaseId == null ? "" : ",\"purchaseId\":\"" + purchaseId + "\"")
					+ "}");
	}

	// The total.

	@Test
	void aRefundWithoutAPurchaseIsSubtractedAndCanLeaveABalanceInFavor() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		buy(phone, account, 0, "100.00", TODAY, "HEALTH");

		Map<String, Object> recorded = refunded(phone, account, null, "350.25", TODAY);

		assertThat(recorded).containsEntry("type", "REFUND")
			.containsEntry("amount", "350.25")
			.doesNotContainKeys("purchaseId", "category");
		assertSpent(phone, account, "-250.25");
		assertThat(ok(get(phone, purchasePath(id(recorded))))).doesNotContainKeys("purchase", "refundable")
			.containsEntry("refunds", List.of());
		// Alone, it can have its own category.
		HttpResponse<String> withCategory = post(phone, TRANSACTIONS,
				refund(null, account.get("id"), cardId(account, 0), "0.75", TODAY).replace("}",
						",\"category\":\"TRAVEL\"}"));
		assertThat(withCategory.statusCode()).isEqualTo(201);
		assertThat(listed(phone, account, "&category=TRAVEL")).containsEntry("total", "-0.75")
			.containsEntry("count", 1L)
			.containsEntry("spent", "-251.00");
	}

	@Test
	void aRefundCountsInThePeriodOfItsOwnDate() throws Exception {
		Map<String, Object> account = created(signIn(), banamex());
		clock.stopAt(Instant.parse("2027-01-12T18:00:00Z"));
		Phone phone = signIn();
		// The first period ends on 8 January, included.
		Map<String, Object> purchase = buy(phone, account, 0, "142.00", "2027-01-08", null);

		Map<String, Object> recorded = refunded(phone, account, purchase, "42.00", "2027-01-09");

		assertThat(recorded).containsEntry("periodNumber", 2L);
		assertSpent(phone, account, "-42.00");
		assertThat(listed(phone, account, "&period=1")).containsEntry("spent", "142.00").containsEntry("count", 1L);
	}

	@Test
	void theFilterOfACardSubtractsOnlyItsRefunds() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		Map<String, Object> purchase = buy(phone, account, 0, "10.00", TODAY, null);
		// The other card of the same account can receive it.
		post(phone, refund(purchase.get("id"), account.get("id"), cardId(account, 1), "4.00", TODAY), 201);

		assertThat(listed(phone, account, "&cardId=" + cardId(account, 0))).containsEntry("total", "10.00");
		assertThat(listed(phone, account, "&cardId=" + cardId(account, 1))).containsEntry("total", "-4.00");
		assertSpent(phone, account, "6.00");
	}

	// With its purchase.

	@Test
	void eachSideShowsTheOther() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "500.00", YESTERDAY, null);
		assertThat(ok(get(phone, purchasePath(id(purchase))))).containsEntry("refundable", "500.00")
			.containsEntry("refunds", List.of());

		String first = id(refunded(phone, account, purchase, "200.00", YESTERDAY));
		String second = id(refunded(phone, account, purchase, "299.99", TODAY));

		Map<String, Object> ofPurchase = ok(get(phone, purchasePath(id(purchase))));
		assertThat(ofPurchase).containsEntry("refundable", "0.01").doesNotContainKey("purchase");
		assertThat(ofPurchase.get("refunds")).isEqualTo(
				List.of(Map.of("id", second, "amount", "299.99", "merchant", MERCHANT, "date", TODAY),
						Map.of("id", first, "amount", "200.00", "merchant", MERCHANT, "date", YESTERDAY)));
		Map<String, Object> ofRefund = ok(get(phone, purchasePath(first)));
		assertThat(ofRefund).doesNotContainKey("refundable").containsEntry("refunds", List.of());
		assertThat(ofRefund.get("purchase")).isEqualTo(
				Map.of("id", id(purchase), "amount", "500.00", "merchant", MERCHANT, "date", YESTERDAY));
		assertThat(transaction(ofRefund)).containsEntry("purchaseId", id(purchase));
	}

	@Test
	void aRefundUsesTheCategoryThatItsPurchaseHasNow() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "10.00", TODAY, "HEALTH");

		Map<String, Object> recorded = refunded(phone, account, purchase, "4.00", TODAY);

		assertThat(recorded).containsEntry("category", "HEALTH");
		assertThat(listed(phone, account, "&category=HEALTH")).containsEntry("total", "6.00").containsEntry("count", 2L);
		Map<String, Object> edited = ok(put(phone, purchasePath(id(recorded)),
				changes(1, account.get("id"), cardId(account, 0), "3.00", MERCHANT, TODAY)));
		assertThat(transaction(edited)).containsEntry("category", "HEALTH");
		assertThat(history(edited)).hasSize(1);
		ok(put(phone, purchasePath(id(purchase)), changes(1, account.get("id"), cardId(account, 0), "10.00", MERCHANT,
				TODAY).replace("}", ",\"category\":\"TRAVEL\"}")));
		assertThat(transaction(ok(get(phone, purchasePath(id(recorded)))))).containsEntry("category", "TRAVEL");
		assertThat(transactions(listed(phone, account, "&category=TRAVEL"))).hasSize(2);
		assertThat(listed(phone, account, "&category=HEALTH")).containsEntry("count", 0L);
		assertThat(listed(phone, account, "&category=NONE")).containsEntry("count", 0L);
	}

	@Test
	void itsRefundsNeverExceedAPurchase() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "500.00", TODAY, null);
		refunded(phone, account, purchase, "200.00", TODAY);

		assertProblem(refund(phone, account, purchase, "300.01", TODAY), 409, EXCEEDS);
		Map<String, Object> rest = refunded(phone, account, purchase, "300.00", TODAY);
		assertProblem(refund(phone, account, purchase, "0.01", TODAY), 409, EXCEEDS);

		// An edit counts the other refunds, but not itself.
		assertProblem(edit(phone, rest, 1, account, "300.01", TODAY), 409, EXCEEDS);
		ok(edit(phone, rest, 1, account, "299.00", TODAY));
		ok(edit(phone, rest, 2, account, "300.00", TODAY));
		assertSpent(phone, account, "0.00");
	}

	@Test
	void simultaneousRefundsNeverExceedAPurchase() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "500.00", TODAY, null);

		assertThat(statuses(4, () -> refund(phone, account, purchase, "200.00", TODAY)))
			.containsExactlyInAnyOrder(201, 201, 409, 409);

		assertSpent(phone, account, "100.00");
	}

	@Test
	void simultaneousEditsOfRefundsNeverExceedAPurchase() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "500.00", TODAY, null);
		Map<String, Object> first = refunded(phone, account, purchase, "100.00", TODAY);
		Map<String, Object> second = refunded(phone, account, purchase, "100.00", TODAY);

		assertThat(inOrder(phone, () -> edit(phone, first, 1, account, "300.00", TODAY),
				() -> edit(phone, second, 1, account, "300.00", TODAY)))
			.containsExactly(200, 409);

		assertSpent(phone, account, "100.00");
	}

	@Test
	void aRepeatedRequestSubtractsOnce() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "142.00", TODAY, "HEALTH");
		String same = refund(id(purchase), account.get("id"), cardId(account, 0), "142.00", TODAY);

		HttpResponse<String> first = post(phone, same, 201);
		HttpResponse<String> second = post(phone, same, 200);

		assertThat(second.body()).isEqualTo(first.body());
		assertThat(count("transactions")).isEqualTo(2);
		// The same request as something else is not a retry.
		for (String other : List.of(same.replace(",\"purchaseId\":\"" + id(purchase) + "\"", ""),
				same.replace(",\"purchaseId\":\"" + id(purchase) + "\"", "").replace("REFUND", "PURCHASE"))) {
			assertProblem(post(phone, TRANSACTIONS, other), 409, "/problems/transaction-already-created");
		}
	}

	@Test
	void aRefundIsNotBeforeItsPurchase() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "142.00", YESTERDAY, null);

		assertProblem(refund(phone, account, purchase, "1.00", "2026-12-21"), 409, BEFORE);
		Map<String, Object> recorded = refunded(phone, account, purchase, "1.00", YESTERDAY);
		assertProblem(edit(phone, recorded, 1, account, "1.00", "2026-12-21"), 409, BEFORE);

		assertProblem(refund(phone, account, purchase, "1.00", "2026-12-24"), 409,
				"/problems/transaction-date-out-of-range");
	}

	@Test
	void aLinkedRefundStaysInTheAccountOfItsPurchase() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> other = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "142.00", TODAY, null);

		assertProblem(refund(phone, other, purchase, "1.00", TODAY), 400, null);
		Map<String, Object> recorded = refunded(phone, account, purchase, "1.00", TODAY);
		assertProblem(edit(phone, recorded, 1, other, "1.00", TODAY), 400, null);

		// Alone, it can move.
		ok(edit(phone, refunded(phone, account, null, "1.00", TODAY), 1, other, "1.00", TODAY));
	}

	@Test
	void aPurchaseKeepsMatchingItsRefunds() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		Map<String, Object> other = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "500.00", "2026-12-21", null);
		String first = id(refunded(phone, account, purchase, "200.00", YESTERDAY));
		String second = id(refunded(phone, account, purchase, "100.00", TODAY));

		assertProblem(edit(phone, purchase, 1, account, "299.99", "2026-12-21"), 409, EXCEEDS);
		assertProblem(edit(phone, purchase, 1, account, "500.00", TODAY), 409, BEFORE);
		assertProblem(edit(phone, purchase, 1, other, "500.00", "2026-12-21"), 409, HAS_REFUNDS);
		assertProblem(delete(phone, purchasePath(id(purchase)), 1), 409, HAS_REFUNDS);
		assertThat(count("transaction_changes")).isZero();

		ok(edit(phone, purchase, 1, account, "300.00", YESTERDAY));
		assertThat(delete(phone, purchasePath(first), 1).statusCode()).isEqualTo(204);
		assertProblem(delete(phone, purchasePath(id(purchase)), 2), 409, HAS_REFUNDS);
		assertThat(delete(phone, purchasePath(second), 1).statusCode()).isEqualTo(204);
		assertThat(delete(phone, purchasePath(id(purchase)), 2).statusCode()).isEqualTo(204);
		assertThat(count("transactions")).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "DELETE", "PUT" })
	void aRefundAndAChangeOfItsPurchaseAtTheSameTimeStillMatch(String method) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "142.00", TODAY, null);

		assertThat(inOrder(phone, () -> refund(phone, account, purchase, "100.00", TODAY),
				() -> method.equals("PUT") ? edit(phone, purchase, 1, account, "99.99", TODAY)
						: delete(phone, purchasePath(id(purchase)), 1)))
			.containsExactly(201, 409);
	}

	@Test
	void aRefundOfADeletedPurchaseFindsNothing() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "142.00", TODAY, null);

		assertThat(inOrder(phone, () -> delete(phone, purchasePath(id(purchase)), 1),
				() -> refund(phone, account, purchase, "100.00", TODAY)))
			.containsExactly(204, 404);
	}

	// What is not accepted.

	@Test
	void onlyAPurchaseHasRefunds() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> alone = refunded(phone, account, null, "10.00", TODAY);

		assertProblem(refund(phone, account, alone, "1.00", TODAY), 404, null);
		assertProblem(refund(phone, account, Map.of("id", UUID.randomUUID().toString()), "1.00", TODAY), 404, null);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "\"type\":\"REFUND\"|\"type\":\"PURCHASE\"", "\"type\":\"REFUND\",|",
			"\"type\":\"REFUND\"|\"type\":\"98765\"", "\"type\":\"REFUND\"|\"type\":\"REFUND\",\"category\":\"HEALTH\"" })
	void invalidDataIsRejectedWithoutRepeatingIt(String original, String replacement, CapturedOutput output)
			throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "142.00", TODAY, null);
		String request = refund(id(purchase), account.get("id"), cardId(account, 0), "1.00", TODAY);

		HttpResponse<String> response = post(phone, TRANSACTIONS,
				request.replace(original, replacement == null ? "" : replacement));

		assertProblem(response, 400, null);
		assertThat(response.body() + output).doesNotContain("98765");
		assertThat(count("transactions")).isEqualTo(1);
	}

	@Test
	void anEditCannotGiveACategoryToALinkedRefund() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "142.00", TODAY, null);
		String id = id(refunded(phone, account, purchase, "1.00", TODAY));

		assertProblem(put(phone, purchasePath(id), changes(1, account.get("id"), cardId(account, 0), "1.00", MERCHANT,
				TODAY).replace("}", ",\"category\":\"HEALTH\"}")), 400, null);
	}

	/** Decided by the owner. The ones that it has can still be changed and deleted. */
	@Test
	void anArchivedAccountTakesNoRefunds() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "142.00", TODAY, null);
		Map<String, Object> recorded = refunded(phone, account, purchase, "1.00", TODAY);
		ok(put(phone, path(account) + "/archived", "{\"version\":1,\"archived\":true}"));

		assertProblem(refund(phone, account, purchase, "1.00", TODAY), 409, "/problems/account-archived");
		assertProblem(refund(phone, account, null, "1.00", TODAY), 409, "/problems/account-archived");

		ok(edit(phone, recorded, 1, account, "2.00", TODAY));
		assertThat(delete(phone, purchasePath(id(recorded)), 2).statusCode()).isEqualTo(204);
	}

	@Test
	void refundsShareTheMaximumsOfTheDay() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> purchase = buy(phone, account, 0, "142.00", TODAY, null);
		Map<String, Object> recorded = refunded(phone, account, purchase, "1.00", TODAY);
		for (int version = 1; version <= 15; version++) {
			ok(edit(phone, recorded, version, account, (10 + version) + ".00", TODAY));
		}
		assertProblem(edit(phone, purchase, 1, account, "141.00", TODAY), 409, "/problems/daily-edit-limit-reached");
		jdbc.update("""
				INSERT INTO transactions (id, user_id, request_id, account_id, card_id, amount, merchant, date, created_at)
				SELECT gen_random_uuid(), user_id, gen_random_uuid(), account_id, card_id, amount, merchant, date, created_at
				FROM transactions, generate_series(1, 198) WHERE type = 'PURCHASE'""");

		assertProblem(refund(phone, account, null, "1.00", TODAY), 409, "/problems/daily-limit-reached");
	}

	// With everything else.

	@Test
	void deletingTheUserDeletesPurchasesWithRefunds() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		refunded(phone, account, buy(phone, account, 0, "142.00", TODAY, null), "1.00", TODAY);

		assertThat(app().deleteAccount(phone, permission(phone)).statusCode()).isEqualTo(204);

		assertNothingLeft();
	}

	/** The database rejects what a mistake in the code would let through. */
	@ParameterizedTest
	@ValueSource(strings = { "UPDATE transactions SET type = 'OTHER'",
			"UPDATE transactions SET type = 'PURCHASE' WHERE type = 'REFUND'",
			"UPDATE transactions SET category = 'HEALTH' WHERE type = 'REFUND'",
			"UPDATE transactions SET purchase_id = gen_random_uuid() WHERE type = 'REFUND'",
			"UPDATE transactions SET user_id = gen_random_uuid() WHERE type = 'REFUND'",
			"DELETE FROM transactions WHERE type = 'PURCHASE'" })
	void theDatabaseRejectsInvalidRows(String sql) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		refunded(phone, account, buy(phone, account, 0, "142.00", TODAY, null), "1.00", TODAY);

		assertThatThrownBy(() -> jdbc.update(sql)).isInstanceOf(DataIntegrityViolationException.class);
	}

	/** The home screen, the cards and the list add up in two different queries. */
	private void assertSpent(Phone phone, Map<String, Object> account, String spent) throws Exception {
		HttpResponse<String> accounts = list(phone);
		ContractTests.assertResponseMatches(PATH, accounts);
		assertThat(accounts(accounts)).filteredOn(found -> found.get("id").equals(account.get("id")))
			.singleElement()
			.satisfies(found -> assertThat(found).containsEntry("spent", spent));
		assertThat(listed(phone, account, "")).containsEntry("spent", spent).containsEntry("total", spent);
	}

	private HttpResponse<String> edit(Phone phone, Map<String, Object> transaction, int version,
			Map<String, Object> account, String amount, String date) throws Exception {
		return put(phone, purchasePath(id(transaction)),
				changes(version, account.get("id"), cardId(account, 0), amount, MERCHANT, date));
	}

	/** With the first card. Without a purchase if it is null. */
	private HttpResponse<String> refund(Phone phone, Map<String, Object> account, Map<String, Object> purchase,
			String amount, String date) throws Exception {
		return post(phone, TRANSACTIONS, refund(purchase == null ? null : id(purchase), account.get("id"),
				cardId(account, 0), amount, date));
	}

	private Map<String, Object> refunded(Phone phone, Map<String, Object> account, Map<String, Object> purchase,
			String amount, String date) throws Exception {
		HttpResponse<String> response = refund(phone, account, purchase, amount, date);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		ContractTests.assertResponseMatches(TRANSACTIONS, response);
		return JSONObjectUtils.parse(response.body());
	}

	private HttpResponse<String> post(Phone phone, String body, int status) throws Exception {
		HttpResponse<String> response = post(phone, TRANSACTIONS, body);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
		return response;
	}

}
