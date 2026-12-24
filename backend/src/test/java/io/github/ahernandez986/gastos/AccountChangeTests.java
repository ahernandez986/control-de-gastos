package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.nimbusds.jose.util.JSONObjectUtils;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.dao.DataIntegrityViolationException;

/** Editing, archiving, replacing and deleting accounts and cards over HTTP, with a real database. */
class AccountChangeTests extends CreditAccountApi {

	private static final String DETAILS = """
			{"version":%d,"alias":"Otra","cutoffDay":10,"paymentDays":20}""";

	private static final String ARCHIVE = "{\"version\":%d,\"archived\":%s}";

	private static final String CARD = "{\"version\":%d,\"ending\":\"%s\",\"type\":\"VIRTUAL\"}";

	private static final String CARD_CHANGES = "{\"version\":%d,\"ending\":\"%s\",\"type\":\"PHYSICAL\",\"active\":%s}";

	// The account.

	@Test
	void everyValueOfAnAccountIsReplaced() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banorte());

		Map<String, Object> edited = ok(put(phone, path(account), """
				{"version":1,"alias":" Nueva ","notificationEnding":"5555","cutoffDay":10,"paymentDays":20}"""));

		assertThat(edited).containsEntry("alias", "Nueva")
			.containsEntry("notificationEnding", "5555")
			.containsEntry("version", 2L)
			.containsEntry("id", account.get("id"))
			.containsEntry("startsOn", "2026-12-23")
			.doesNotContainKey("spendingLimit");
		assertThat(period(edited)).isEqualTo(period(account));
		assertThat(accounts(list(phone))).containsExactly(edited);
		assertThat(ok(put(phone, path(account), """
				{"version":2,"alias":"Nueva","notificationEnding":"5555","cutoffDay":10,"paymentDays":20,
				 "spendingLimit":"900.50"}"""))).containsEntry("spendingLimit", "900.50");
	}

	/** 9 January is in the second period, so the first one keeps its dates. */
	@Test
	void anotherCutoffDayChangesTheOpenPeriodAndNotTheClosedOnes() throws Exception {
		Map<String, Object> account = created(signIn(), banamex());
		clock.stopAt(Instant.parse("2027-01-12T18:00:00Z"));
		Phone phone = signIn();
		String terms = "\"cutoffDay\":25,\"paymentDays\":15";

		Map<String, Object> before = accounts(list(phone)).getFirst();

		HttpResponse<String> preview = post(phone, path(account) + "/preview", "{" + terms + "}");

		assertThat(preview.statusCode()).isEqualTo(200);
		ContractTests.assertResponseMatches(path(account) + "/preview", preview);
		assertThat(accounts(list(phone))).as("the preview stores nothing").containsExactly(before);
		assertThat(period(before)).containsEntry("cutoff", "2027-02-10");
		Map<String, Object> edited = ok(
				put(phone, path(account), "{\"version\":1,\"alias\":\"Inventada\"," + terms + "}"));
		assertThat(period(edited)).isEqualTo(JSONObjectUtils.parse(preview.body()))
			.containsEntry("number", 2L)
			.containsEntry("start", "2027-01-09")
			.containsEntry("cutoff", "2027-01-25")
			.containsEntry("paymentDue", "2027-02-09");
		assertThat(edited).containsEntry("cutoffDay", 25L).containsEntry("paymentDays", 15L);
		assertThat(rules()).containsExactly("1:10", "2:25");
		assertThat(accounts(list(phone))).containsExactly(edited);
		// In the same period, the last change wins.
		assertThat(period(ok(put(phone, path(account), DETAILS.formatted(2))))).containsEntry("start", "2027-01-09")
			.containsEntry("cutoff", "2027-02-10");
		assertThat(rules()).containsExactly("1:10", "2:10");
	}

	@Test
	void theSameTermsAddNoRule() throws Exception {
		Map<String, Object> account = created(signIn(), banamex());
		clock.stopAt(Instant.parse("2027-01-12T18:00:00Z"));

		ok(put(signIn(), path(account), DETAILS.formatted(1)));

		assertThat(rules()).containsExactly("1:10");
	}

	@Test
	void anArchivedAccountIsStillListedAndCanBeRestored() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		assertThat(account).containsEntry("archived", false);

		assertThat(ok(put(phone, path(account) + "/archived", ARCHIVE.formatted(1, true)))).containsEntry("archived", true);

		assertThat(accounts(list(phone))).singleElement()
			.satisfies(listed -> assertThat(listed).containsEntry("archived", true));
		assertThat(ok(put(phone, path(account) + "/archived", ARCHIVE.formatted(2, false))))
			.containsEntry("archived", false)
			.containsEntry("version", 3L);
	}

	@Test
	void anAccountWithoutTransactionsIsDeletedWithItsCards() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		Map<String, Object> other = created(phone, banamex());

		assertThat(delete(phone, path(account), 1).statusCode()).isEqualTo(204);

		assertThat(accounts(list(phone))).containsExactly(other);
		for (String table : List.of("credit_accounts", "cutoff_rules", "cards")) {
			assertThat(count(table)).as(table).isEqualTo(1);
		}
		assertProblem(delete(phone, path(account), 1), 404, null);
	}

	/** The privacy notice promises it. */
	@Test
	void whatHasTransactionsIsNeverDeleted() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		String card = cardId(account, 0);
		when(history.accountsAndCardsOf(phone.user()))
			.thenReturn(Set.of(UUID.fromString((String) account.get("id")), UUID.fromString(card)));

		assertProblem(delete(phone, path(account), 1), 409, "/problems/has-transactions");
		assertProblem(delete(phone, card(account, card), 1), 409, "/problems/has-transactions");
		assertProblem(put(phone, card(account, card), CARD_CHANGES.formatted(1, "999", true)), 409,
				"/problems/has-transactions");

		assertThat(accounts(list(phone))).singleElement().satisfies(listed -> {
			assertThat(listed).containsEntry("hasTransactions", true).containsEntry("version", 1L);
			assertThat(cards(listed)).extracting(found -> found.get("hasTransactions")).containsExactly(true, false);
		});
		// They can still be put away, and the rest of the card changes.
		assertThat(cards(ok(put(phone, card(account, card), CARD_CHANGES.formatted(1, "111", false)))).getFirst())
			.containsEntry("active", false);
		ok(put(phone, path(account) + "/archived", ARCHIVE.formatted(2, true)));
	}

	@Test
	void theTransactionsOfACardDoNotProtectTheOthers() throws Exception {
		Phone phone = signIn();
		Map<String, Object> used = created(phone, banamex());
		Map<String, Object> account = created(phone, twoCards());
		when(history.accountsAndCardsOf(phone.user())).thenReturn(Set.of(UUID.fromString((String) used.get("id")),
				UUID.fromString(cardId(used, 0)), UUID.fromString(cardId(account, 0))));

		ok(put(phone, card(account, cardId(account, 1)), CARD_CHANGES.formatted(1, "333", true)));
		ok(delete(phone, card(account, cardId(account, 1)), 2));
		assertThat(delete(phone, path(account), 3).statusCode()).isEqualTo(204);

		assertThat(accounts(list(phone))).extracting(found -> found.get("id")).containsExactly(used.get("id"));
	}

	/** Also of the same person. */
	@Test
	void aCardIsOnlyKnownInItsAccount() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		Map<String, Object> other = created(phone, twoCards());
		String card = card(account, cardId(other, 1));

		assertProblem(put(phone, card, CARD_CHANGES.formatted(1, "333", true)), 404, null);
		assertProblem(delete(phone, card, 1), 404, null);
		assertProblem(post(phone, path(account) + "/cards",
				CARD.formatted(1, "333").replace("}", ",\"replaces\":\"" + cardId(other, 1) + "\"}")), 404, null);

		assertThat(accounts(list(phone))).containsExactlyInAnyOrder(account, other);
	}

	// The cards.

	@Test
	void aCardIsAddedAndReplaced() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		clock.stopAt(NOW.plusSeconds(1));

		HttpResponse<String> added = post(phone, path(account) + "/cards",
				CARD.formatted(1, "222").replace("}", ",\"alias\":\"En línea\"}"));

		assertThat(added.statusCode()).isEqualTo(201);
		ContractTests.assertResponseMatches(path(account) + "/cards", added);
		assertThat(cards(JSONObjectUtils.parse(added.body()))).extracting(card -> card.get("ending"), card -> card.get("active"))
			.containsExactly(tuple("111", true),
					tuple("222", true));
		clock.stopAt(NOW.plusSeconds(2));
		HttpResponse<String> replaced = post(phone, path(account) + "/cards",
				CARD.formatted(2, "333").replace("}", ",\"replaces\":\"" + cardId(account, 0) + "\"}"));
		assertThat(replaced.statusCode()).isEqualTo(201);
		assertThat(accounts(list(phone))).containsExactly(JSONObjectUtils.parse(replaced.body()));
		assertThat(cards(JSONObjectUtils.parse(replaced.body()))).extracting(card -> card.get("ending") + " " + card.get("active"))
			.containsExactly("111 false", "222 true", "333 true");
	}

	@Test
	void aCardIsEditedDeactivatedActivatedAndDeleted() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		String card = card(account, cardId(account, 1));

		Map<String, Object> edited = ok(put(phone, card, CARD_CHANGES.formatted(1, "333", false)));
		assertThat(cards(edited).get(1)).containsEntry("ending", "333")
			.containsEntry("type", "PHYSICAL")
			.containsEntry("active", false)
			.doesNotContainKey("alias");
		assertThat(accounts(list(phone))).containsExactly(edited);
		assertThat(cards(ok(put(phone, card, CARD_CHANGES.formatted(2, "333", true)))).get(1)).containsEntry("active", true);

		HttpResponse<String> deleted = delete(phone, card, 3);
		assertThat(cards(ok(deleted))).extracting(found -> found.get("ending")).containsExactly("111");
		assertThat(count("cards")).isEqualTo(1);
		assertProblem(delete(phone, card, 4), 404, null);
	}

	@Test
	void banamexKeepsAnActiveCardAndBanorteDoesNotNeedOne() throws Exception {
		Phone phone = signIn();
		Map<String, Object> banamex = created(phone, banamex());
		String last = card(banamex, cardId(banamex, 0));

		assertProblem(delete(phone, last, 1), 409, "/problems/last-active-card");
		assertProblem(put(phone, last, CARD_CHANGES.formatted(1, "111", false)), 409, "/problems/last-active-card");

		Map<String, Object> banorte = created(phone,
				banorte().replace("[]", "[{\"ending\":\"1111\",\"type\":\"PHYSICAL\"}]"));
		assertThat(cards(ok(delete(phone, card(banorte, cardId(banorte, 0)), 1)))).isEmpty();
	}

	@Test
	void anAccountHasNoRepeatedEndingAndNoMoreThanTwentyCards() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		String inactive = card(account, cardId(account, 1));
		ok(put(phone, inactive, CARD_CHANGES.formatted(1, "222", false)));

		assertProblem(post(phone, path(account) + "/cards", CARD.formatted(2, "222")), 409,
				"/problems/card-ending-taken");
		assertProblem(put(phone, inactive, CARD_CHANGES.formatted(2, "111", true)), 409, "/problems/card-ending-taken");
		for (int i = 2; i < 20; i++) {
			assertThat(post(phone, path(account) + "/cards", CARD.formatted(i, 300 + i)).statusCode()).isEqualTo(201);
		}
		assertProblem(post(phone, path(account) + "/cards", CARD.formatted(20, "999")), 409,
				"/problems/card-limit-reached");
		assertThat(count("cards")).isEqualTo(20);
	}

	// Two changes at the same time.

	@ParameterizedTest
	@ValueSource(ints = { 0, 1, 3, Integer.MAX_VALUE })
	void aChangeOfAnotherVersionChangesNothing(int version) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		account = ok(put(phone, path(account), DETAILS.formatted(1)));
		String card = card(account, cardId(account, 1));

		for (HttpResponse<String> response : List.of(put(phone, path(account), DETAILS.formatted(version)),
				put(phone, path(account) + "/archived", ARCHIVE.formatted(version, true)),
				post(phone, path(account) + "/cards", CARD.formatted(version, "333")),
				put(phone, card, CARD_CHANGES.formatted(version, "333", true)), delete(phone, card, version),
				delete(phone, path(account), version))) {
			assertThat(response.statusCode()).isEqualTo(409);
			assertThat(response.body()).contains("/problems/account-changed");
		}

		assertThat(accounts(list(phone))).containsExactly(account);
	}

	@Test
	void onlyOneOfTheSimultaneousChangesWins() throws Exception {
		Phone phone = signIn();
		String account = path(created(phone, banamex()));

		assertThat(statuses(4, () -> put(phone, account, DETAILS.formatted(1)))).containsExactlyInAnyOrder(200, 409, 409,
				409);

		assertThat(accounts(list(phone)).getFirst()).containsEntry("version", 2L);
	}

	// The deletion of the user (docs/adr/0011).

	@ParameterizedTest
	@ValueSource(strings = { "edit", "archive", "delete", "add card", "edit card", "delete card" })
	void aChangeThatArrivesDuringTheDeletionOfTheUserFindsNothing(String change) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		String permission = permission(phone);

		assertThat(inOrder(phone, () -> app().deleteAccount(phone, permission), () -> send(change, phone, account)))
			.containsExactly(204, 401);

		assertNothingLeft();
	}

	@Test
	void theDeletionOfTheUserAlsoDeletesWhatAChangeJustAdded() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String permission = permission(phone);

		assertThat(inOrder(phone, () -> send("add card", phone, account), () -> app().deleteAccount(phone, permission)))
			.containsExactly(201, 204);

		assertNothingLeft();
	}

	/** After a restart the list in memory is empty, so only the database knows (RA-02). */
	@ParameterizedTest
	@ValueSource(strings = { "edit", "archive", "delete", "add card", "edit card", "delete card", "preview" })
	void theTokenOfAClosedSessionChangesNothing(String change) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, twoCards());
		jdbc.update("UPDATE sessions SET revoked_at = started_at, revocation_reason = 'SIGNED_OUT'");

		assertThat(send(change, phone, account).statusCode()).isEqualTo(401);

		assertThat(accounts(list(signIn()))).containsExactly(account);
	}

	// Invalid data.

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			"version":1,         | ''
			"version":1          | "version":null
			"version":1          | "version":"98765x"
			"version":1          | "version":1.5
			"Otra"               | null
			"Otra"               | ""
			"cutoffDay":10       | "cutoffDay":32
			"cutoffDay":10,      | ''
			"paymentDays":20     | "paymentDays":0
			"paymentDays":20     | "paymentDays":20,"spendingLimit":"98765"
			"paymentDays":20     | "paymentDays":20,"spendingLimit":"0.00"
			"paymentDays":20     | "paymentDays":20,"notificationEnding":"9876"
			""")
	void invalidDetailsAreRejectedWithoutRepeatingThem(String original, String replacement, CapturedOutput output)
			throws Exception {
		assertRejected("", DETAILS.formatted(1), original, replacement, output);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			"version":1,         | ''
			"222"                | "98765"
			"222"                | null
			"VIRTUAL"            | "98765"
			"VIRTUAL"            | null
			"VIRTUAL"            | "VIRTUAL","replaces":"98765"
			"VIRTUAL"            | "VIRTUAL","alias":""
			""")
	void invalidCardsAreRejectedWithoutRepeatingThem(String original, String replacement, CapturedOutput output)
			throws Exception {
		assertRejected("/cards", CARD.formatted(1, "222"), original, replacement, output);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			/archived | {"version":1}
			/archived | {"archived":true}
			/archived | {"version":1,"archived":"98765"}
			/archived | null
			/cards/%s | {"version":1,"ending":"111","type":"PHYSICAL"}
			/cards/%s | {"version":1,"ending":"98765","type":"PHYSICAL","active":true}
			/cards/%s | {"ending":"111","type":"PHYSICAL","active":true}
			""")
	void incompleteChangesAreRejected(String path, String body, CapturedOutput output) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());

		HttpResponse<String> response = put(phone, path(account) + path.formatted(cardId(account, 0)), body);

		assertProblem(response, 400, null);
		assertThat(response.body() + output).doesNotContain("9876");
		assertThat(accounts(list(phone))).containsExactly(account);
	}

	@Test
	void aCardNumberInAChangedNameIsNeverRepeated(CapturedOutput output) throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String number = "5555 6666 7777 8884";

		for (HttpResponse<String> response : List.of(
				put(phone, path(account), DETAILS.formatted(1).replace("Otra", number)),
				post(phone, path(account) + "/cards",
						CARD.formatted(1, "222").replace("}", ",\"alias\":\"" + number + "\"}")),
				put(phone, card(account, cardId(account, 0)),
						CARD_CHANGES.formatted(1, "111", true).replace("}", ",\"alias\":\"" + number + "\"}")))) {
			assertProblem(response, 400, "/problems/alias-not-allowed");
			assertThat(response.body() + output).doesNotContain("7777");
		}
		assertThat(accounts(list(phone))).containsExactly(account);
	}

	@Test
	void aDeletionNeedsItsVersionAndAPreviewValidTerms() throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());

		assertThat(app().call("DELETE", path(account), "", phone.accessToken()).statusCode()).isEqualTo(400);
		assertThat(app().call("DELETE", card(account, cardId(account, 0)), "", phone.accessToken()).statusCode())
			.isEqualTo(400);
		for (String body : List.of("{}", "{\"cutoffDay\":0,\"paymentDays\":20}", "{\"cutoffDay\":10}", "null")) {
			assertProblem(post(phone, path(account) + "/preview", body), 400, null);
		}
	}

	@Test
	void theDatabaseRejectsAnInvalidVersion() throws Exception {
		created(signIn(), banamex());

		assertThatThrownBy(() -> jdbc.update("UPDATE credit_accounts SET version = 0"))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	// Helpers.

	private void assertRejected(String path, String body, String original, String replacement, CapturedOutput output)
			throws Exception {
		Phone phone = signIn();
		Map<String, Object> account = created(phone, banamex());
		String broken = body.replace(original, replacement);
		assertThat(broken).isNotEqualTo(body);

		HttpResponse<String> response = app().call(path.isEmpty() ? "PUT" : "POST", path(account) + path, broken,
				phone.accessToken());

		assertProblem(response, 400, null);
		assertThat(response.body() + output).doesNotContain("9876");
		assertThat(accounts(list(phone))).containsExactly(account);
	}

	/** Valid on an account with two cards that nobody has changed. */
	private HttpResponse<String> send(String change, Phone phone, Map<String, Object> account) throws Exception {
		String card = card(account, cardId(account, 0));
		return switch (change) {
			case "edit" -> put(phone, path(account), DETAILS.formatted(1));
			case "archive" -> put(phone, path(account) + "/archived", ARCHIVE.formatted(1, true));
			case "delete" -> delete(phone, path(account), 1);
			case "add card" -> post(phone, path(account) + "/cards", CARD.formatted(1, "333"));
			case "edit card" -> put(phone, card, CARD_CHANGES.formatted(1, "333", true));
			case "delete card" -> delete(phone, card, 1);
			case "preview" -> post(phone, path(account) + "/preview", "{\"cutoffDay\":5,\"paymentDays\":20}");
			default -> throw new IllegalArgumentException(change);
		};
	}

	private static String twoCards() {
		return banamex().replace("}]", "},{\"ending\":\"222\",\"type\":\"VIRTUAL\",\"alias\":\"En línea\"}]");
	}

	private Map<String, Object> created(Phone phone, String body) throws Exception {
		HttpResponse<String> response = create(phone, body);
		assertThat(response.statusCode()).isEqualTo(201);
		return JSONObjectUtils.parse(response.body());
	}

	private static Map<String, Object> ok(HttpResponse<String> response) throws Exception {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		ContractTests.assertResponseMatches(response.request().uri().getPath(), response);
		return JSONObjectUtils.parse(response.body());
	}

	private HttpResponse<String> put(Phone phone, String path, String body) throws Exception {
		return app().call("PUT", path, body, phone.accessToken());
	}

	private HttpResponse<String> delete(Phone phone, String path, int version) throws Exception {
		return app().call("DELETE", path + "?version=" + version, "", phone.accessToken());
	}

	private List<String> rules() {
		return jdbc.queryForList("SELECT from_period || ':' || cutoff_day FROM cutoff_rules ORDER BY from_period",
				String.class);
	}

	private static String path(Map<String, Object> account) {
		return CreditAccountTests.PATH + "/" + account.get("id");
	}

	private static String card(Map<String, Object> account, String cardId) {
		return path(account) + "/cards/" + cardId;
	}

	private static String cardId(Map<String, Object> account, int index) {
		return (String) cards(account).get(index).get("id");
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> cards(Map<String, Object> account) {
		return (List<Map<String, Object>>) account.get("cards");
	}

}
