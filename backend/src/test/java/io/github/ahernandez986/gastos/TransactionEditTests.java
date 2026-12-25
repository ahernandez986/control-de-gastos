package io.github.ahernandez986.gastos;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;


import com.nimbusds.jose.util.JSONObjectUtils;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import io.github.ahernandez986.gastos.auth.adapter.FakeGoogle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.dao.DataIntegrityViolationException;

import static io.github.ahernandez986.gastos.TransactionTests.MERCHANT;
import static io.github.ahernandez986.gastos.TransactionTests.TRANSACTIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/** Listing, editing and deleting purchases over HTTP, with a real database. */
class TransactionEditTests extends CreditAccountApi {

	private static final String TODAY = "2026-12-23";

	/** Every value of an edit, without a category. Without a card if it is null. */
	static String changes(int version, Object accountId, Object cardId, String amount, String merchant, String date) {
		return """
				{"version":%d,"accountId":"%s",%s"amount":"%s","merchant":"%s","date":"%s"}""".formatted(version,
				accountId, cardId == null ? "" : "\"cardId\":\"" + cardId + "\",", amount, merchant, date);
	}

	// The list.

	@Test
	void theListShowsOnePeriodWithTheSameTotalAsItsAccount() throws Exception {
		Map<String, Object> account = created(signIn(), twoCards());
		clock.stopAt(Instant.parse("2027-01-12T18:00:00Z"));
		Phone phone = signIn();
		// The first period ends on 8 January, included.
		for (var purchase : Map.of("2026-12-11", "1.00", "2027-01-08", "2.10", "2027-01-09", "4.00", "2027-01-12", "8.20")
			.entrySet()) {
			buy(phone, account, 0, purchase.getValue(), purchase.getKey(), null);
		}

		Map<String, Object> open = listed(phone, account, "");
		Map<String, Object> closed = listed(phone, account, "&period=1");

		assertThat(open).containsEntry("spent", "12.20")
			.containsEntry("total", "12.20")
			.containsEntry("count", 2L)
			.containsEntry("today", "2027-01-12")
			.doesNotContainKey("nextCursor");
		assertThat(open.get("spent")).isEqualTo(accounts(list(phone)).getFirst().get("spent"));
		assertThat(open.get("period")).isEqualTo(Map.of("number", 2L, "start", "2027-01-09", "cutoff",
				period(accounts(list(phone)).getFirst()).get("cutoff"), "confirmed", false, "open", true));
		assertThat(dates(open)).containsExactly("2027-01-12", "2027-01-09");
		assertThat(closed).containsEntry("spent", "3.10");
		assertThat(closed.get("period")).isEqualTo(Map.of("number", 1L, "start", "2026-12-11", "cutoff", "2027-01-08",
				"confirmed", false, "open", false));
		assertThat(dates(closed)).containsExactly("2027-01-08", "2026-12-11");
		assertThat(transactions(closed)).allSatisfy(found -> assertThat(found).containsEntry("periodNumber", 1L));
	}

	@ParameterizedTest
	@CsvSource({ "0, 404", "2, 404", "-1, 404", "2147483647, 404", "2147483648, 400", "x, 400" })
	void aPeriodThatDoesNotExistIsNotFound(String period, int status) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());

		assertTimeoutPreemptively(Duration.ofSeconds(5),
				() -> assertThat(get(phone, query(account, "&period=" + period)).statusCode()).isEqualTo(status));
	}

	@Test
	void theFiltersChangeTheListButNotTheTotalOfThePeriod() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		buy(phone, account, 0, "1.00", TODAY, "HEALTH");
		buy(phone, account, 1, "2.00", TODAY, "HEALTH");
		buy(phone, account, 1, "4.00", TODAY, null);
		String second = "&cardId=" + cardId(account, 1);

		for (var expected : Map.of("", "7.00", "&category=HEALTH", "3.00", "&category=NONE", "4.00", second, "6.00",
				second + "&category=HEALTH", "2.00", "&category=TRAVEL", "0.00")
			.entrySet()) {
			Map<String, Object> found = listed(phone, account, expected.getKey());

			assertThat(found).as(expected.getKey())
				.containsEntry("total", expected.getValue())
				.containsEntry("spent", "7.00")
				.containsEntry("count", (long) transactions(found).size());
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "&category=", "&category=OTHERS", "&category=health", "&cardId=98765", "&cursor=",
			"&cursor=98765", "&cursor=2026-02-30_1_00000000-0000-0000-0000-000000000000" })
	void anInvalidFilterIsRejectedWithoutRepeatingIt(String filter, CapturedOutput output) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());

		HttpResponse<String> response = get(phone, query(account, filter));

		assertProblem(response, 400, null);
		assertThat(response.body() + output).doesNotContain("98765");
	}

	@Test
	void anUnknownAccountOrTheCardOfAnotherOneIsNotFound() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> other = created(phone, banamex());

		assertProblem(get(phone, query(Map.of("id", UUID.randomUUID()), "")), 404, null);
		assertProblem(get(phone, query(account, "&cardId=" + cardId(other, 0))), 404, null);
	}

	/** All of them at the same moment, so that only the identifier tells them apart. */
	@Test
	void thePagesShowEveryPurchaseOnce() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		buy(phone, account, 0, "1.00", TODAY, null);
		jdbc.update("""
				INSERT INTO transactions (id, user_id, request_id, account_id, card_id, amount, merchant, date, created_at)
				SELECT gen_random_uuid(), user_id, gen_random_uuid(), account_id, card_id, amount, merchant,
				       date - (n % 3), created_at
				FROM transactions, generate_series(1, 200) n""");

		List<Object> ids = new ArrayList<>();
		List<Integer> sizes = new ArrayList<>();
		String cursor = "";
		while (cursor != null) {
			Map<String, Object> page = listed(phone, account, cursor);
			assertThat(page).containsEntry("count", 201L).containsEntry("total", "201.00");
			ids.addAll(transactions(page).stream().map(found -> found.get("id")).toList());
			sizes.add(transactions(page).size());
			cursor = page.get("nextCursor") == null ? null : "&cursor=" + page.get("nextCursor");
		}

		assertThat(sizes).containsExactly(100, 100, 1);
		assertThat(ids).doesNotHaveDuplicates().hasSize(201);
		jdbc.update("DELETE FROM transactions WHERE id = ?::uuid", ids.getLast());
		assertThat(listed(phone, account, "")).containsKey("nextCursor");
		jdbc.update("DELETE FROM transactions WHERE id IN (SELECT id FROM transactions LIMIT 100)");
		assertThat(listed(phone, account, "")).as("exactly one page").doesNotContainKey("nextCursor");
	}

	/** The identifiers are random, so enough of them to not be in order by chance. */
	@Test
	void theLastRecordedOfADayGoesFirst() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		List<Object> recorded = new ArrayList<>();
		for (int second = 0; second < 8; second++) {
			clock.stopAt(Instant.parse("2026-12-23T18:00:00Z").plusSeconds(second));
			recorded.addFirst(id(buy(phone, account, 0, "1.00", TODAY, null)));
		}

		assertThat(transactions(listed(phone, account, "")).stream().map(found -> found.get("id")).toList())
			.isEqualTo(recorded);
	}

	// The edit and its history.

	@Test
	void anEditChangesTheTotalAndKeepsEveryValueInTheHistory() throws Exception {
		Phone phone = signIn();
		Map<String, Object> first = created(phone, twoCards());
		clock.stopAt(NOW.plusSeconds(1));
		Map<String, Object> second = created(phone, banorte());
		String id = id(buy(phone, first, 0, "142.00", TODAY, "HEALTH"));
		clock.stopAt(NOW.plusSeconds(60));

		Map<String, Object> edited = ok(put(phone, purchasePath(id),
				changes(1, second.get("id"), null, "99.50", " Café Luna ", TODAY)));

		assertThat(edited.get("transaction")).isEqualTo(Map.of("id", id, "version", 2L, "accountId", second.get("id"),
				"amount", "99.50", "merchant", "Café Luna", "date", TODAY, "periodNumber", 1L));
		assertThat(history(edited)).containsExactlyInAnyOrder(
				change("ACCOUNT", first.get("id"), second.get("id")), change("CARD", cardId(first, 0), null),
				change("AMOUNT", "142.00", "99.50"), change("MERCHANT", MERCHANT, "Café Luna"),
				change("CATEGORY", "HEALTH", null));
		assertThat(accounts(list(phone))).extracting(found -> found.get("spent")).containsExactly("0.00", "99.50");
		clock.stopAt(NOW.plusSeconds(120));
		ok(put(phone, purchasePath(id), changes(2, second.get("id"), null, "99.50", "Café Luna", TODAY)
			.replace("}", ",\"category\":\"TRAVEL\"}")));
		Map<String, Object> read = ok(get(phone, purchasePath(id)));
		assertThat(history(read)).hasSize(6).first().isEqualTo(Map.of("field", "CATEGORY", "newValue", "TRAVEL",
				"changedAt", "2026-12-23T18:02:00Z"));
	}

	@Test
	void anotherDateMovesThePurchaseToItsPeriod() throws Exception {
		Map<String, Object> account = created(signIn(), banamex());
		clock.stopAt(Instant.parse("2027-01-12T18:00:00Z"));
		Phone phone = signIn();
		String id = id(buy(phone, account, 0, "142.00", "2027-01-09", null));

		Map<String, Object> edited = ok(put(phone, purchasePath(id),
				changes(1, account.get("id"), cardId(account, 0), "142.00", MERCHANT, "2027-01-08")));

		assertThat(transaction(edited)).containsEntry("periodNumber", 1L);
		assertThat(edited.get("period")).isEqualTo(Map.of("number", 1L, "start", "2026-12-11", "cutoff", "2027-01-08",
				"confirmed", false, "open", false));
		assertThat(ok(get(phone, purchasePath(id)))).isEqualTo(edited);
		assertThat(history(edited)).singleElement()
			.satisfies(found -> assertThat(found).containsEntry("oldValue", "2027-01-09").containsEntry("newValue",
					"2027-01-08"));
		assertThat(listed(phone, account, "")).containsEntry("spent", "0.00");
		assertThat(listed(phone, account, "&period=1")).containsEntry("spent", "142.00");
	}

	@Test
	void anEditWithoutDifferencesStoresNothing() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String id = id(buy(phone, account, 0, "142.00", TODAY, null));

		Map<String, Object> same = ok(put(phone, purchasePath(id),
				changes(1, account.get("id"), cardId(account, 0), "142.00", MERCHANT, TODAY)));

		assertThat(transaction(same)).containsEntry("version", 1L);
		assertThat(count("transaction_changes")).isZero();
	}

	@Test
	void anOldVersionIsRejected() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String id = id(buy(phone, account, 0, "142.00", TODAY, null));
		ok(edit(phone, id, 1, account, "1.00"));

		assertProblem(edit(phone, id, 1, account, "2.00"), 409, "/problems/transaction-changed");
		assertProblem(edit(phone, id, 3, account, "2.00"), 409, "/problems/transaction-changed");
		assertProblem(delete(phone, purchasePath(id), 1), 409, "/problems/transaction-changed");

		assertThat(transaction(ok(get(phone, purchasePath(id))))).containsEntry("amount", "1.00")
			.containsEntry("version", 2L);
	}

	@Test
	void onlyOneOfTwoSimultaneousEditsIsStored() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String id = id(buy(phone, account, 0, "142.00", TODAY, null));

		assertThat(inOrder(phone, () -> edit(phone, id, 1, account, "1.00"), () -> edit(phone, id, 1, account, "2.00")))
			.containsExactly(200, 409);

		assertThat(listed(phone, account, "")).containsEntry("spent", "1.00");
		assertThat(count("transaction_changes")).isEqualTo(1);
	}

	@Test
	void anInvalidEditChangesNothing(CapturedOutput output) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> other = created(phone, banamex());
		String id = id(buy(phone, account, 0, "142.00", TODAY, null));
		String valid = changes(1, account.get("id"), cardId(account, 0), "1.00", "Otra", TODAY);

		assertProblem(put(phone, purchasePath(id), valid.replace("Otra", "Tienda 5555 6666 7777 8884")), 400,
				"/problems/merchant-not-allowed");
		for (String amount : List.of("0.00", "10000000.00", "1", "98765")) {
			assertProblem(put(phone, purchasePath(id), valid.replace("1.00", amount)), 400, null);
		}
		assertProblem(put(phone, purchasePath(id), valid.replace("\"version\":1,", "")), 400, null);
		assertProblem(put(phone, purchasePath(id), changes(1, account.get("id"), null, "1.00", "Otra", TODAY)), 400, null);
		for (String date : List.of("2026-12-10", "2026-12-24", "+999999999-12-31")) {
			assertTimeoutPreemptively(Duration.ofSeconds(5),
					() -> assertProblem(put(phone, purchasePath(id), valid.replace(TODAY, date)), 409,
							"/problems/transaction-date-out-of-range"));
		}
		assertProblem(put(phone, purchasePath(id), valid.replace(cardId(account, 0), cardId(other, 0))), 404, null);
		assertProblem(put(phone, purchasePath(UUID.randomUUID()), valid), 404, null);

		assertThat(output.toString()).doesNotContain("7777", "98765");
		assertThat(transaction(ok(get(phone, purchasePath(id))))).containsEntry("version", 1L)
			.containsEntry("amount", "142.00");
		assertThat(count("transaction_changes")).isZero();
	}

	/** Its purchases can still be corrected and deleted, but it takes no others. */
	@Test
	void anArchivedAccountKeepsItsPurchasesAndTakesNoOthers() throws Exception {
		Phone phone = signIn();
		Map<String, Object> archived = created(phone, banamex());
		Map<String, Object> open = created(phone, banamex());
		String inside = id(buy(phone, archived, 0, "142.00", TODAY, null));
		String deleted = id(buy(phone, archived, 0, "8.00", TODAY, null));
		String outside = id(buy(phone, open, 0, "142.00", TODAY, null));
		ok(put(phone, path(archived) + "/archived", "{\"version\":1,\"archived\":true}"));

		assertThat(listed(phone, archived, "")).containsEntry("spent", "150.00");
		assertThat(delete(phone, purchasePath(deleted), 1).statusCode()).isEqualTo(204);
		assertThat(listed(phone, archived, "")).containsEntry("spent", "142.00");
		ok(edit(phone, inside, 1, archived, "1.00"));
		assertProblem(edit(phone, outside, 1, archived, "142.00"), 409, "/problems/account-archived");
		ok(edit(phone, inside, 2, open, "1.00"));
		assertProblem(edit(phone, inside, 3, archived, "1.00"), 409, "/problems/account-archived");
		assertThat(delete(phone, purchasePath(outside), 1).statusCode()).isEqualTo(204);
	}

	/** The owner decided 5. An edit of several fields is one. */
	@Test
	void aPersonEditsFiveTimesADay() throws Exception {
		// The night of the 23rd in Mexico, when it is already the 24th in UTC.
		clock.stopAt(Instant.parse("2026-12-24T03:00:00Z"));
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String first = id(buy(phone, account, 0, "142.00", TODAY, null));
		String second = id(buy(phone, account, 0, "142.00", TODAY, null));
		for (int version = 1; version <= 4; version++) {
			ok(put(phone, purchasePath(first), changes(version, account.get("id"), cardId(account, 0), version + ".00",
					"Tienda " + version, TODAY)));
		}

		assertThat(statuses(2, () -> edit(phone, second, 1, account, "1.00"))).containsExactlyInAnyOrder(200, 409);

		assertProblem(edit(phone, first, 5, account, "9.00"), 409, "/problems/daily-edit-limit-reached");
		// Without differences there is nothing to count, and a deletion is not an edit.
		ok(put(phone, purchasePath(first), changes(5, account.get("id"), cardId(account, 0), "4.00", "Tienda 4", TODAY)));
		Phone other = app().signIn(LoginFlow.person("100000000000000000002", FakeGoogle.OTHER_EMAIL), "Ajeno");
		Map<String, Object> foreign = created(other, banamex());
		ok(edit(other, id(buy(other, foreign, 0, "142.00", TODAY, null)), 1, foreign, "1.00"));
		clock.stopAt(Instant.parse("2026-12-24T05:59:59Z"));
		assertThat(edit(signIn(), first, 5, account, "9.00").statusCode()).isEqualTo(409);
		clock.stopAt(Instant.parse("2026-12-24T06:00:00Z"));
		ok(edit(signIn(), first, 5, account, "9.00"));
		assertThat(delete(signIn(), purchasePath(second), 2).statusCode()).isEqualTo(204);
	}

	/** Accepted by the owner: the history that counts them goes with the purchase. */
	@Test
	void aDeletedPurchaseGivesBackItsEditsOfTheDay() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String edited = id(buy(phone, account, 0, "142.00", TODAY, null));
		String other = id(buy(phone, account, 0, "142.00", TODAY, null));
		for (int version = 1; version <= 5; version++) {
			ok(edit(phone, edited, version, account, version + ".00"));
		}
		assertProblem(edit(phone, other, 1, account, "1.00"), 409, "/problems/daily-edit-limit-reached");

		assertThat(delete(phone, purchasePath(edited), 6).statusCode()).isEqualTo(204);

		ok(edit(phone, other, 1, account, "1.00"));
	}

	// The deletion.

	/** The privacy notice promises that the history goes too. */
	@Test
	void aDeletionRemovesThePurchaseAndItsHistoryForGood() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String deleted = id(buy(phone, account, 0, "142.00", TODAY, null));
		String kept = id(buy(phone, account, 0, "2.00", TODAY, null));
		ok(edit(phone, deleted, 1, account, "1.00"));
		ok(edit(phone, kept, 1, account, "3.00"));

		assertThat(delete(phone, purchasePath(deleted), 2).statusCode()).isEqualTo(204);

		assertProblem(get(phone, purchasePath(deleted)), 404, null);
		assertProblem(delete(phone, purchasePath(deleted), 2), 404, null);
		assertThat(jdbc.queryForList("SELECT transaction_id::text FROM transaction_changes", String.class))
			.containsExactly(kept);
		assertThat(accounts(list(phone)).getFirst()).containsEntry("spent", "3.00");
		assertThat(delete(phone, purchasePath(kept), 2).statusCode()).isEqualTo(204);
		// Without purchases, the account can be deleted again.
		assertThat(delete(phone, path(account), 1).statusCode()).isEqualTo(204);
	}

	@Test
	void aDeletionNeedsItsVersion() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String id = id(buy(phone, account, 0, "142.00", TODAY, null));

		assertThat(app().call("DELETE", purchasePath(id), "", phone.accessToken()).statusCode()).isEqualTo(400);

		assertThat(count("transactions")).isEqualTo(1);
	}

	// At the same time as the deletion of the user or of an account (docs/adr/0011).

	@Test
	void anEditAndTheDeletionOfTheUserLeaveNothing() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String id = id(buy(phone, account, 0, "142.00", TODAY, null));
		String permission = permission(phone);

		assertThat(inOrder(phone, () -> edit(phone, id, 1, account, "1.00"),
				() -> app().deleteAccount(phone, permission)))
			.containsExactly(200, 204);

		assertNothingLeft();
	}

	@ParameterizedTest
	@ValueSource(strings = { "PUT", "DELETE" })
	void aChangeThatArrivesDuringTheDeletionOfTheUserFindsNoSession(String method) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String id = id(buy(phone, account, 0, "142.00", TODAY, null));
		String permission = permission(phone);

		assertThat(inOrder(phone, () -> app().deleteAccount(phone, permission),
				() -> method.equals("PUT") ? edit(phone, id, 1, account, "1.00") : delete(phone, purchasePath(id), 1)))
			.containsExactly(204, 401);

		assertNothingLeft();
	}

	@Test
	void anAccountIsNotDeletedWhileAPurchaseMovesIntoIt() throws Exception {
		Phone phone = signIn();
		Map<String, Object> from = created(phone, banamex());
		Map<String, Object> to = created(phone, banamex());
		String id = id(buy(phone, from, 0, "142.00", TODAY, null));

		assertThat(inOrder(phone, () -> edit(phone, id, 1, to, "142.00"), () -> delete(phone, path(to), 1)))
			.containsExactly(200, 409);
	}

	/** After a restart the list in memory is empty, so only the database knows (RA-02). */
	@Test
	void theTokenOfAClosedSessionReadsAndChangesNothing() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String id = id(buy(phone, account, 0, "142.00", TODAY, null));
		jdbc.update("UPDATE sessions SET revoked_at = started_at, revocation_reason = 'SIGNED_OUT'");

		assertThat(get(phone, query(account, "")).statusCode()).isEqualTo(401);
		assertThat(get(phone, purchasePath(id)).statusCode()).isEqualTo(401);
		assertThat(edit(phone, id, 1, account, "1.00").statusCode()).isEqualTo(401);
		assertThat(delete(phone, purchasePath(id), 1).statusCode()).isEqualTo(401);

		assertThat(jdbc.queryForObject("SELECT version FROM transactions", Integer.class)).isEqualTo(1);
	}

	// The database rejects what a mistake in the code would let through.

	@ParameterizedTest
	@ValueSource(strings = { "UPDATE transactions SET version = 0", "UPDATE transaction_changes SET version = 1",
			"UPDATE transaction_changes SET field = 'OTHER'", "UPDATE transaction_changes SET new_value = NULL",
			"UPDATE transaction_changes SET new_value = old_value",
			"UPDATE transaction_changes SET new_value = repeat('x', 61)",
			"UPDATE transaction_changes SET user_id = gen_random_uuid()", """
					INSERT INTO transaction_changes
					SELECT gen_random_uuid(), user_id, transaction_id, version, field, old_value, new_value, changed_at
					FROM transaction_changes""" })
	void theDatabaseRejectsInvalidRows(String sql) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		ok(edit(phone, id(buy(phone, account, 0, "142.00", TODAY, null)), 1, account, "1.00"));

		assertThatThrownBy(() -> jdbc.update(sql)).isInstanceOf(DataIntegrityViolationException.class);
	}

	private HttpResponse<String> edit(Phone phone, String id, int version, Map<String, Object> account, String amount)
			throws Exception {
		return put(phone, purchasePath(id),
				changes(version, account.get("id"), cardId(account, 0), amount, MERCHANT, TODAY));
	}

	private Map<String, Object> buy(Phone phone, Map<String, Object> account, int card, String amount, String date,
			String category) throws Exception {
		String body = TransactionTests.purchase(UUID.randomUUID(), account.get("id"), cardId(account, card), date)
			.replace("142.00", amount);
		HttpResponse<String> response = post(phone, TRANSACTIONS,
				category == null ? body : body.replace("}", ",\"category\":\"" + category + "\"}"));
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return JSONObjectUtils.parse(response.body());
	}

	private Map<String, Object> listed(Phone phone, Map<String, Object> account, String filters) throws Exception {
		return ok(get(phone, query(account, filters)));
	}

	private HttpResponse<String> get(Phone phone, String path) throws Exception {
		return app().call("GET", path, "", phone.accessToken());
	}

	private static String query(Map<String, Object> account, String filters) {
		return TRANSACTIONS + "?accountId=" + account.get("id") + filters;
	}

	private static String purchasePath(Object id) {
		return TRANSACTIONS + "/" + id;
	}

	private static String id(Map<String, Object> purchase) {
		return (String) purchase.get("id");
	}

	private static Map<String, Object> change(String field, Object from, Object to) {
		Map<String, Object> change = new HashMap<>(
				Map.of("field", field, "oldValue", from, "changedAt", "2026-12-23T18:01:00Z"));
		if (to != null) {
			change.put("newValue", to);
		}
		return change;
	}

	private static List<Object> dates(Map<String, Object> list) {
		return transactions(list).stream().map(found -> found.get("date")).toList();
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> transactions(Map<String, Object> list) {
		return (List<Map<String, Object>>) list.get("transactions");
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> transaction(Map<String, Object> detail) {
		return (Map<String, Object>) detail.get("transaction");
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> history(Map<String, Object> detail) {
		return (List<Map<String, Object>>) detail.get("changes");
	}

}
