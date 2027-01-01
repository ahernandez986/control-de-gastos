package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.nimbusds.jose.util.JSONObjectUtils;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import io.github.ahernandez986.gastos.auth.UserDeletedEvent;
import io.github.ahernandez986.gastos.auth.adapter.FakeGoogle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.dao.DataIntegrityViolationException;

/** Recording purchases over HTTP, and the total of each period, with a real database. */
class TransactionTests extends CreditAccountApi {

	static final String TRANSACTIONS = "/api/v1/transactions";

	static final String MERCHANT = "Tienda Inventada";

	/** A valid purchase, with only what the contract requires. Without a card if it is null. */
	static String purchase(UUID requestId, Object accountId, Object cardId, String date) {
		return """
				{"requestId":"%s","accountId":"%s",%s"amount":"142.00","merchant":"%s","date":"%s"}"""
			.formatted(requestId, accountId, cardId == null ? "" : "\"cardId\":\"" + cardId + "\",", MERCHANT, date);
	}

	/** On the first day of an account that was just created, with its first card. */
	static String purchaseIn(HttpResponse<String> created) throws Exception {
		Map<String, Object> account = JSONObjectUtils.parse(created.body());
		return purchase(UUID.randomUUID(), account.get("id"), cardId(account, 0), (String) account.get("startsOn"));
	}

	@Test
	void aPurchaseIsRecordedAndAddsToItsPeriod() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		String request = with(purchase(account, cardId(account, 0)), "merchant", " Café Luna 🛒 ").replace("}",
				",\"category\":\"RESTAURANTS\"}");

		HttpResponse<String> response = post(phone, TRANSACTIONS, request);

		assertThat(response.statusCode()).isEqualTo(201);
		ContractTests.assertResponseMatches(TRANSACTIONS, response);
		Map<String, Object> recorded = JSONObjectUtils.parse(response.body());
		assertThat(recorded.remove("id")).isNotNull();
		assertThat(recorded.remove("type")).isEqualTo("PURCHASE");
		assertThat(recorded.remove("status")).isEqualTo("CONFIRMED");
		assertThat(recorded).isEqualTo(Map.of("accountId", account.get("id"), "cardId", cardId(account, 0), "amount",
				"142.00", "merchant", "Café Luna 🛒", "date", "2026-12-23", "category", "RESTAURANTS", "periodNumber", 1L, "version", 1L,
				"movedByHand", false));
		HttpResponse<String> listed = list(phone);
		ContractTests.assertResponseMatches(PATH, listed);
		assertThat(accounts(listed)).singleElement().satisfies(found -> {
			assertThat(found).containsEntry("spent", "142.00").containsEntry("hasTransactions", true);
			assertThat(cards(found)).extracting(card -> card.get("hasTransactions")).containsExactly(true, false);
		});
	}

	/** An empty category is not "other": nobody chose it. */
	@Test
	void aPurchaseOfBanorteNeedsNeitherACardNorACategory() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banorte());

		Map<String, Object> recorded = bought(phone, account, null);

		assertThat(recorded).doesNotContainKeys("cardId", "category");
		assertThat(jdbc.queryForMap("SELECT card_id, category FROM transactions")).containsEntry("card_id", null)
			.containsEntry("category", null);
		assertThat(lastUsed(phone)).isEqualTo(Map.of("accountId", account.get("id")));
	}

	@Test
	void aPurchaseOfBanorteCanSayItsCard() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone,
				banorte().replace("[]", "[{\"ending\":\"1111\",\"type\":\"PHYSICAL\"}]"));

		assertThat(bought(phone, account, cardId(account, 0))).containsEntry("cardId", cardId(account, 0));
	}

	@Test
	void banamexNeedsACard() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());

		assertProblem(post(phone, TRANSACTIONS, purchase(account, null)), 400, null);

		assertThat(count("transactions")).isZero();
	}

	/** Such as one made before the card was replaced. */
	@Test
	void anInactiveCardStillRecordsPurchases() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		String card = cardId(account, 0);
		ok(put(phone, card(account, card), "{\"version\":1,\"ending\":\"111\",\"type\":\"PHYSICAL\",\"active\":false}"));

		assertThat(bought(phone, account, card)).containsEntry("cardId", card);
	}

	@Test
	void theAccountAndTheCardMustBeOfThePersonAndGoTogether() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> other = created(phone, banamex());

		assertProblem(post(phone, TRANSACTIONS, purchase(account, cardId(other, 0))), 404, null);
		assertProblem(post(phone, TRANSACTIONS, purchase(Map.of("id", UUID.randomUUID()), null)), 404, null);

		assertThat(count("transactions")).isZero();
	}

	@Test
	void anArchivedAccountRecordsNothingUntilItIsRestored() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String request = purchase(account, cardId(account, 0));
		ok(put(phone, path(account) + "/archived", "{\"version\":1,\"archived\":true}"));

		assertProblem(post(phone, TRANSACTIONS, request), 409, "/problems/account-archived");

		ok(put(phone, path(account) + "/archived", "{\"version\":2,\"archived\":false}"));
		assertThat(post(phone, TRANSACTIONS, request).statusCode()).isEqualTo(201);
	}

	// The amount.

	@ParameterizedTest
	@CsvSource({ "0.01, 201", "9999999.99, 201", "0.00, 400", "10000000.00, 400", "-1.00, 400", "1, 400", "1.5, 400",
			"1.234, 400", "01.00, 400", "1e3, 400", "'1,000.00', 400", "'', 400", "１.00, 400" })
	void amountsGoFromOneCentToTenMillionWithTwoDecimals(String amount, int status) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());

		HttpResponse<String> response = post(phone, TRANSACTIONS,
				with(purchase(account, cardId(account, 0)), "amount", amount));

		assertThat(response.statusCode()).isEqualTo(status);
		assertThat(accounts(list(phone)).getFirst()).containsEntry("spent", status == 201 ? amount : "0.00");
	}

	/** With floating point it would be 0.30000000000000004. */
	@Test
	void theTotalIsExact() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());

		post(phone, TRANSACTIONS, with(purchase(account, cardId(account, 0)), "amount", "0.10"));
		post(phone, TRANSACTIONS, with(purchase(account, cardId(account, 1)), "amount", "0.20"));

		assertThat(accounts(list(phone)).getFirst()).containsEntry("spent", "0.30");
	}

	// The date.

	@ParameterizedTest
	@CsvSource({ "2026-12-10, 409", "2026-12-11, 201", "2026-12-23, 201", "2026-12-24, 409" })
	void theDateGoesFromTheStartOfTheAccountToToday(String date, int status) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());

		HttpResponse<String> response = post(phone, TRANSACTIONS,
				purchase(UUID.randomUUID(), account.get("id"), cardId(account, 0), date));

		assertThat(response.statusCode()).isEqualTo(status);
		if (status == 409) {
			assertProblem(response, 409, "/problems/transaction-date-out-of-range");
		}
	}

	/** Java reads these dates. Going month by month until the last one would block the database for minutes. */
	@ParameterizedTest
	@ValueSource(strings = { "+999999999-12-31", "-999999999-01-01", "9999-12-31" })
	void aVeryDistantDateIsRejectedAtOnce(String date) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String request = purchase(UUID.randomUUID(), account.get("id"), cardId(account, 0), date);

		assertTimeoutPreemptively(Duration.ofSeconds(5), () -> assertProblem(post(phone, TRANSACTIONS, request), 409,
				"/problems/transaction-date-out-of-range"));
	}

	/** 23:59 in Mexico City is already the next day in UTC. */
	@Test
	void todayIsTheOneOfMexicoCity() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String tomorrow = purchase(UUID.randomUUID(), account.get("id"), cardId(account, 0), "2026-12-24");
		clock.stopAt(Instant.parse("2026-12-24T05:59:59Z"));
		phone = signIn();
		assertThat(JSONObjectUtils.parse(list(phone).body())).containsEntry("today", "2026-12-23");
		assertProblem(post(phone, TRANSACTIONS, tomorrow), 409, "/problems/transaction-date-out-of-range");

		clock.stopAt(Instant.parse("2026-12-24T06:00:00Z"));

		assertThat(JSONObjectUtils.parse(list(phone).body())).containsEntry("today", "2026-12-24");
		assertThat(post(phone, TRANSACTIONS, tomorrow).statusCode()).isEqualTo(201);
	}

	/** The first period ends on 8 January, included. */
	@Test
	void eachPurchaseCountsInThePeriodOfItsDate() throws Exception {
		Map<String, Object> account = created(signIn(), banamex());
		clock.stopAt(Instant.parse("2027-01-12T18:00:00Z"));
		Phone phone = signIn();
		for (var purchase : Map.of("2026-12-11", "1.00", "2027-01-08", "2.00", "2027-01-09", "4.00", "2027-01-12", "8.00")
			.entrySet()) {
			HttpResponse<String> response = post(phone, TRANSACTIONS,
					with(purchase(UUID.randomUUID(), account.get("id"), cardId(account, 0), purchase.getKey()), "amount",
							purchase.getValue()));

			assertThat(JSONObjectUtils.parse(response.body())).containsEntry("periodNumber",
					purchase.getKey().compareTo("2027-01-08") <= 0 ? 1L : 2L);
		}

		assertThat(accounts(list(phone)).getFirst()).containsEntry("spent", "12.00");
		// Another cutoff day moves the end of the open period, not its start.
		assertThat(ok(put(phone, path(account),
				"{\"version\":1,\"alias\":\"Otra\",\"cutoffDay\":25,\"paymentDays\":20}"))).containsEntry("spent", "12.00");
	}

	@Test
	void eachAccountHasItsOwnTotalAndPeriod() throws Exception {
		Phone phone = signIn();
		Map<String, Object> first = created(phone, banamex());
		clock.stopAt(NOW.plusSeconds(1));
		Map<String, Object> second = created(phone, banorte());
		clock.stopAt(NOW.plusSeconds(2));
		created(phone, banorte());
		// The period of the second one is still open on 9 January.
		clock.stopAt(Instant.parse("2027-01-09T18:00:00Z"));
		phone = signIn();
		post(phone, TRANSACTIONS, purchase(UUID.randomUUID(), first.get("id"), cardId(first, 0), "2026-12-23"));
		post(phone, TRANSACTIONS, purchase(UUID.randomUUID(), second.get("id"), null, "2026-12-23"));

		assertThat(accounts(list(phone))).extracting(found -> found.get("spent"))
			.containsExactly("0.00", "142.00", "0.00");
		assertThat(accounts(list(phone))).extracting(found -> found.get("hasTransactions"))
			.containsExactly(true, true, false);
	}

	/** By when it was recorded, not by its date. */
	@Test
	void theLastUsedCardIsTheOneOfTheLastRecordedPurchase() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		assertThat(JSONObjectUtils.parse(list(phone).body())).doesNotContainKey("lastUsed");
		bought(phone, account, cardId(account, 0));
		clock.stopAt(NOW.plusSeconds(1));

		post(phone, TRANSACTIONS, purchase(UUID.randomUUID(), account.get("id"), cardId(account, 1), "2026-12-11"));

		assertThat(lastUsed(phone))
			.isEqualTo(Map.of("accountId", account.get("id"), "cardId", cardId(account, 1)));
	}

	// Retries.

	@Test
	void sendingTheSameFormTwiceRecordsOnePurchase() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String request = purchase(account, cardId(account, 0));
		HttpResponse<String> first = post(phone, TRANSACTIONS, request);
		// Also when the account no longer records anything.
		ok(put(phone, path(account) + "/archived", "{\"version\":1,\"archived\":true}"));

		HttpResponse<String> second = post(phone, TRANSACTIONS, request);

		assertThat(second.statusCode()).isEqualTo(200);
		ContractTests.assertResponseMatches(TRANSACTIONS, second);
		assertThat(second.body()).isEqualTo(first.body());
		assertProblem(post(phone, TRANSACTIONS, with(request, "amount", "142.01")), 409,
				"/problems/transaction-already-created");
		assertThat(accounts(list(phone)).getFirst()).containsEntry("spent", "142.00");
	}

	@Test
	void simultaneousRequestsRecordOnePurchaseAndNeverPassTheMaximumOfTheDay() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String same = purchase(account, cardId(account, 0));
		assertThat(statuses(4, () -> post(phone, TRANSACTIONS, same))).containsExactlyInAnyOrder(201, 200, 200, 200);
		jdbc.update("""
				INSERT INTO transactions (id, user_id, request_id, account_id, card_id, amount, merchant, date, created_at)
				SELECT gen_random_uuid(), user_id, gen_random_uuid(), account_id, card_id, amount, merchant, date, created_at
				FROM transactions, generate_series(1, 197)""");

		assertThat(statuses(4, () -> post(phone, TRANSACTIONS, purchase(account, cardId(account, 0)))))
			.containsExactlyInAnyOrder(201, 201, 409, 409);

		assertThat(count("transactions")).isEqualTo(200);
		assertProblem(post(phone, TRANSACTIONS, purchase(account, cardId(account, 0))), 409,
				"/problems/daily-limit-reached");
		// A retry still finds its purchase.
		assertThat(post(phone, TRANSACTIONS, same).statusCode()).isEqualTo(200);
		// The maximum is of each person, and starts again at midnight in Mexico City.
		Phone other = app().signIn(LoginFlow.person("100000000000000000002", FakeGoogle.OTHER_EMAIL), "Ajeno");
		Map<String, Object> foreign = created(other, banamex());
		assertThat(bought(other, foreign, cardId(foreign, 0))).isNotEmpty();
		clock.stopAt(Instant.parse("2026-12-24T05:59:59Z"));
		assertThat(post(signIn(), TRANSACTIONS, purchase(account, cardId(account, 0))).statusCode()).isEqualTo(409);
		clock.stopAt(Instant.parse("2026-12-24T06:00:00Z"));
		assertThat(post(signIn(), TRANSACTIONS, purchase(account, cardId(account, 0))).statusCode()).isEqualTo(201);
	}

	// A purchase and a change of its account at the same time.

	@ParameterizedTest
	@ValueSource(strings = { "delete account", "delete card", "change ending" })
	void nothingIsDeletedWhileAPurchaseIsRecorded(String change) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());

		assertThat(inOrder(phone, () -> post(phone, TRANSACTIONS, purchase(account, cardId(account, 0))),
				() -> send(change, phone, account)))
			.containsExactly(201, 409);

		assertThat(accounts(list(phone))).singleElement()
			.satisfies(found -> assertThat(found).containsEntry("version", 1L).containsEntry("spent", "142.00"));
	}

	@ParameterizedTest
	@CsvSource({ "delete account, 204", "delete card, 200" })
	void aPurchaseThatArrivesDuringADeletionFindsNothing(String change, int status) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());

		assertThat(inOrder(phone, () -> send(change, phone, account),
				() -> post(phone, TRANSACTIONS, purchase(account, cardId(account, 0)))))
			.containsExactly(status, 404);

		assertThat(count("transactions")).isZero();
	}

	private HttpResponse<String> send(String change, Phone phone, Map<String, Object> account) throws Exception {
		String card = card(account, cardId(account, 0));
		return switch (change) {
			case "delete account" -> delete(phone, path(account), 1);
			case "delete card" -> delete(phone, card, 1);
			case "change ending" ->
				put(phone, card, "{\"version\":1,\"ending\":\"333\",\"type\":\"PHYSICAL\",\"active\":true}");
			default -> throw new IllegalArgumentException(change);
		};
	}

	// The deletion of the user (docs/adr/0011).

	@Test
	void deletingTheUserDeletesTheirPurchasesAndNoOther() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		bought(phone, account, cardId(account, 0));
		Phone other = app().signIn(LoginFlow.person("100000000000000000002", FakeGoogle.OTHER_EMAIL), "Ajeno");
		Map<String, Object> foreign = created(other, banamex());
		bought(other, foreign, cardId(foreign, 0));

		assertThat(app().deleteAccount(phone, permission(phone)).statusCode()).isEqualTo(204);

		awaitNoPendingEvents();
		assertThat(jdbc.queryForList("SELECT user_id FROM transactions", UUID.class)).containsExactly(other.user());
		// The event can arrive twice.
		transaction.executeWithoutResult(status -> events.publishEvent(new UserDeletedEvent(userOf(phone))));
		awaitNoPendingEvents();
		assertThat(count("transactions")).isEqualTo(1);
	}

	@Test
	void aDeletionOfTheUserThatArrivesDuringAPurchaseDeletesItToo() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String permission = permission(phone);

		assertThat(inOrder(phone, () -> post(phone, TRANSACTIONS, purchase(account, cardId(account, 0))),
				() -> app().deleteAccount(phone, permission)))
			.containsExactly(201, 204);

		assertNothingLeft();
	}

	@Test
	void aPurchaseThatArrivesDuringTheDeletionOfTheUserRecordsNothing() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String permission = permission(phone);

		assertThat(inOrder(phone, () -> app().deleteAccount(phone, permission),
				() -> post(phone, TRANSACTIONS, purchase(account, cardId(account, 0)))))
			.containsExactly(204, 401);

		assertNothingLeft();
	}

	/** After a restart the list in memory is empty, so only the database knows (RA-02). */
	@Test
	void theTokenOfAClosedSessionRecordsNothing() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		jdbc.update("UPDATE sessions SET revoked_at = started_at, revocation_reason = 'SIGNED_OUT'");

		assertThat(post(phone, TRANSACTIONS, purchase(account, cardId(account, 0))).statusCode()).isEqualTo(401);

		assertThat(count("transactions")).isZero();
	}

	// Invalid data.

	@Test
	void aCardNumberInTheMerchantIsNeverRepeated(CapturedOutput output) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());

		HttpResponse<String> response = post(phone, TRANSACTIONS,
				with(purchase(account, cardId(account, 0)), "merchant", "Tienda 5555 6666 7777 8884"));

		assertProblem(response, 400, "/problems/merchant-not-allowed");
		assertThat(response.body() + output).doesNotContain("7777", "8884");
		assertThat(count("transactions")).isZero();
	}

	/** Some do not even have the type that Java expects, and that error quotes the value. */
	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			"requestId":"        | "requestId":"98765
			"requestId"          | "other"
			"accountId":"        | "accountId":"98765
			"accountId"          | "other"
			"cardId":"           | "cardId":"98765
			"142.00"             | 98765
			"142.00"             | null
			"142.00"             | "98765"
			"Tienda Inventada"   | null
			"Tienda Inventada"   | "  "
			"Tienda Inventada"   | "98765\\n"
			"Tienda Inventada"   | {"a":"98765"}
			"2026-12-23"         | "98765"
			"2026-12-23"         | "2026-02-30"
			"2026-12-23"         | null
			"date"               | "category":"98765","date"
			"date"               | "category":0,"date"
			""")
	void invalidDataIsRejectedWithoutRepeatingIt(String original, String replacement, CapturedOutput output)
			throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String body = purchase(account, cardId(account, 0));
		// A line break in the middle, because the ones at the ends are removed.
		String broken = body.replace(original, replacement.replace("\\n\"", "\\nx\""));
		assertThat(broken).isNotEqualTo(body);

		HttpResponse<String> response = post(phone, TRANSACTIONS, broken);

		assertProblem(response, 400, null);
		assertThat(response.body() + output).doesNotContain("9876");
		assertThat(count("transactions")).isZero();
	}

	// The database rejects what a mistake in the code would let through.

	@ParameterizedTest
	@ValueSource(strings = { "UPDATE transactions SET amount = 0", "UPDATE transactions SET amount = 10000000",
			"UPDATE transactions SET merchant = ''", "UPDATE transactions SET merchant = repeat('x', 61)",
			"UPDATE transactions SET category = 'UNKNOWN'", "UPDATE transactions SET date = NULL", """
					INSERT INTO transactions (id, user_id, request_id, account_id, amount, merchant, date, created_at)
					SELECT gen_random_uuid(), user_id, request_id, account_id, amount, merchant, date, created_at
					FROM transactions""" })
	void theDatabaseRejectsInvalidRows(String sql) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		bought(phone, account, cardId(account, 0));

		assertThatThrownBy(() -> jdbc.update(sql)).isInstanceOf(DataIntegrityViolationException.class);
	}

	/** The one of the code, the contract and the database are the same list. */
	@ParameterizedTest
	@ValueSource(strings = { "GROCERIES", "RESTAURANTS", "TRANSPORT", "HEALTH", "HOME", "ONLINE_SHOPPING", "CLOTHING",
			"ENTERTAINMENT", "SUBSCRIPTIONS", "EDUCATION", "TRAVEL", "OTHER" })
	void everyCategoryIsRecorded(String category) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banorte());

		HttpResponse<String> response = post(phone, TRANSACTIONS,
				purchase(account, null).replace("}", ",\"category\":\"" + category + "\"}"));

		assertThat(response.statusCode()).isEqualTo(201);
		ContractTests.assertResponseMatches(TRANSACTIONS, response);
		assertThat(JSONObjectUtils.parse(response.body())).containsEntry("category", category);
	}

	/** Changes a text field of a request. */
	private static String with(String request, String field, String value) {
		String original = switch (field) {
			case "amount" -> "142.00";
			case "merchant" -> MERCHANT;
			default -> throw new IllegalArgumentException(field);
		};
		return request.replace("\"" + original + "\"", "\"" + value + "\"");
	}

	private Object lastUsed(Phone phone) throws Exception {
		return JSONObjectUtils.parse(list(phone).body()).get("lastUsed");
	}

}
