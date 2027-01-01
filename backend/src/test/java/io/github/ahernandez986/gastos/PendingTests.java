package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.nimbusds.jose.util.JSONObjectUtils;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import io.github.ahernandez986.gastos.auth.ExpiredModuleData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;

/** What waits for the person, and how they resolve it. IngestionTests covers how it got there. All is invented. */
class PendingTests extends CreditAccountApi {

	private static final String TODAY = "2026-12-23";

	private static final String DISCARD = "{\"action\":\"DISCARD\"}";

	private static final String REVIEWED = "/problems/notification-already-reviewed";

	/** The card 999 is of nobody. */
	private static final String UNKNOWN_CARD = IngestionTests.purchase("TIENDA AZUL", "999", "150.00", "23/12/26",
			"012345");

	@Autowired
	List<ExpiredModuleData> expired;

	private Phone phone;

	private String token;

	private Map<String, Object> account;

	@BeforeEach
	void signInWithACard() throws Exception {
		phone = signIn();
		token = app().captureToken(phone, PERSON);
		account = created(phone, twoCards());
	}

	static String completed(Object account, Object card, String amount, String merchant, String date) {
		return """
				{"action":"COMPLETE","transaction":{"accountId":"%s","cardId":"%s","amount":"%s","merchant":"%s","date":"%s"}}"""
			.formatted(account, card, amount, merchant, date);
	}

	// The list.

	@Test
	void withoutAnythingPendingTheListIsEmpty() throws Exception {
		assertThat(pending()).isEqualTo(
				JSONObjectUtils.parse("{\"count\":0,\"withoutAmount\":0,\"knownAmount\":\"0.00\",\"notifications\":[]}"));
	}

	@Test
	void theListSaysTheReasonAndWhatWasRecognizedWithoutAddingItToTheSpending() throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		clock.stopAt(NOW.plusSeconds(1));
		capture("PENDING", "Cargo raro por $80.00 en TIENDA ROJA");
		capture("RECORDED", UNKNOWN_CARD.replace("999", "111").replace("150.00", "35.00"));

		Map<String, Object> list = pending();

		assertThat(list).containsEntry("count", 2L).containsEntry("withoutAmount", 1L).containsEntry("knownAmount", "150.00");
		assertThat(items(list)).hasSize(2);
		assertThat(items(list).getFirst()).as("the newest first")
			.containsEntry("reason", "UNKNOWN_TEXT")
			.containsEntry("text", "Cargo raro por $80.00 en TIENDA ROJA")
			.containsOnlyKeys("id", "source", "type", "reason", "text", "receivedAt");
		assertThat(items(list).getLast()).containsEntry("reason", "UNKNOWN_CARD")
			.containsEntry("source", "BANAMEX_APP")
			.containsEntry("type", "PURCHASE")
			.containsEntry("ending", "999")
			.containsEntry("merchant", "TIENDA AZUL")
			.containsEntry("amount", "150.00")
			// 11:10:20 in Mexico City.
			.containsEntry("operatedAt", "2026-12-23T17:10:20Z")
			.containsEntry("receivedAt", NOW.toString())
			// Everything is known, so its text is of no use.
			.doesNotContainKey("text");
		assertThat(accounts(list(phone)).getFirst()).containsEntry("spent", "35.00");
	}

	@Test
	void theListHasTheHundredNewestAndTheTotalsOfAll() throws Exception {
		jdbc.update("""
				INSERT INTO ingestion_events (id, user_id, source, status, reason, merchant, amount, created_at)
				SELECT gen_random_uuid(), ?, 'BANAMEX_APP', 'PENDING', 'UNKNOWN_CARD', 'Tienda ' || n, 9999999.99,
				       ?::timestamptz + n * interval '1 second'
				FROM generate_series(1, 120) n""", phone.user(), Timestamp.from(NOW));

		Map<String, Object> list = pending();

		assertThat(list).containsEntry("count", 120L).containsEntry("knownAmount", "1199999998.80");
		assertThat(items(list)).hasSize(100);
		assertThat(items(list).getFirst()).containsEntry("merchant", "Tienda 120");
		assertThat(items(list).getLast()).containsEntry("merchant", "Tienda 21");
	}

	/** Even if the purge has not come. */
	@Test
	void aTextOfThirtyDaysIsNeverShownAndItCanStillBeCompleted() throws Exception {
		capture("PENDING", "Cargo raro por $80.00");
		Instant expires = NOW.plus(Duration.ofDays(30));
		clock.stopAt(expires.minusMillis(1));
		phone = signIn();
		assertThat(items(pending()).getFirst()).containsKey("text");

		clock.stopAt(expires);
		assertThat(items(pending()).getFirst()).containsOnlyKeys("id", "source", "type", "reason", "receivedAt");
		purgeAt(expires);
		assertThat(items(pending())).hasSize(1);

		assertThat(complete(onlyId(), "80.00", "Tienda Roja").statusCode()).isEqualTo(204);

		assertThat(amounts()).containsExactly("80.00");
		assertThat(pending()).containsEntry("count", 0L);
	}

	// Completing.

	@Test
	void aCompletedOneIsRecordedLikeOneMadeByHand() throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		String body = completed(account.get("id"), cardId(account, 0), "151.00", "Tienda Azul", "2026-12-22")
			.replace("\"}}", "\",\"category\":\"CLOTHING\"}}");

		HttpResponse<String> response = review(onlyId(), body);

		assertThat(response.statusCode()).as(response.body()).isEqualTo(204);
		assertThat(transactions(listed(phone, account, ""))).singleElement()
			.satisfies(purchase -> assertThat(purchase).containsEntry("type", "PURCHASE")
				.containsEntry("amount", "151.00")
				.containsEntry("merchant", "Tienda Azul")
				.containsEntry("date", "2026-12-22")
				.containsEntry("category", "CLOTHING")
				.containsEntry("cardId", cardId(account, 0)));
		assertThat(accounts(list(phone)).getFirst()).containsEntry("spent", "151.00");
		assertThat(pending()).containsEntry("count", 0L);
		// What the bank wrote, to recognize a resend.
		assertThat(jdbc.queryForMap("SELECT * FROM ingestion_events")).containsEntry("status", "RECORDED")
			.containsEntry("merchant", "TIENDA AZUL")
			.containsEntry("bank_authorization", "012345")
			.containsEntry("transaction_id", jdbc.queryForObject("SELECT id FROM transactions", UUID.class));
	}

	@Test
	void itCanBeARefund() throws Exception {
		capture("PENDING", UNKNOWN_CARD);

		assertThat(review(onlyId(), completed("150.00", "Tienda Azul").replace("{\"accountId", "{\"type\":\"REFUND\",\"accountId"))
			.statusCode()).isEqualTo(204);

		assertThat(accounts(list(phone)).getFirst()).containsEntry("spent", "-150.00");
	}

	@Test
	void completingItTwiceRecordsOne() throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		String id = onlyId();
		assertThat(complete(id, "150.00", "Tienda Azul").statusCode()).isEqualTo(204);

		assertThat(complete(id, "150.00", "Tienda Azul").statusCode()).as("the same").isEqualTo(204);
		assertProblem(complete(id, "151.00", "Tienda Azul"), 409, REVIEWED);
		assertProblem(review(id, DISCARD), 409, REVIEWED);

		assertThat(amounts()).containsExactly("150.00");
	}

	@Test
	void fromTwoPhonesAtTheSameTimeItRecordsOne() throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		String id = onlyId();

		assertThat(statuses(6, () -> complete(id, "150.00", "Tienda Azul"))).containsOnly(204);
		assertThat(count("transactions")).isEqualTo(1);

		capture("PENDING", UNKNOWN_CARD.replace("012345", "222222"));
		String another = onlyId();
		assertThat(inOrder(phone, () -> complete(another, "10.00", "Uno"), () -> complete(another, "20.00", "Dos")))
			.containsExactly(204, 409);
		assertThat(amounts()).containsExactlyInAnyOrder("150.00", "10.00");
	}

	@Test
	void completingAndDiscardingAtTheSameTimeDoesOnlyTheFirst() throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		String id = onlyId();
		assertThat(inOrder(phone, () -> review(id, DISCARD), () -> complete(id, "150.00", "Tienda")))
			.containsExactly(204, 409);
		assertThat(count("transactions")).isZero();

		capture("PENDING", UNKNOWN_CARD.replace("012345", "222222"));
		String another = onlyId();
		assertThat(inOrder(phone, () -> complete(another, "150.00", "Tienda"), () -> review(another, DISCARD)))
			.containsExactly(204, 409);
		assertThat(count("transactions")).isEqualTo(1);
	}

	/** The bank charged it before the card was replaced. */
	@Test
	void anInactiveCardAlsoCompletes() throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		jdbc.update("UPDATE cards SET active = FALSE WHERE ending = '111'");

		assertThat(complete(onlyId(), "150.00", "Tienda").statusCode()).isEqualTo(204);
	}

	/** The person deleted it, so a late retry does not bring it back. */
	@Test
	void aRetryDoesNotRepeatADeletedMovement() throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		String id = onlyId();
		complete(id, "150.00", "Tienda Azul");
		UUID purchase = jdbc.queryForObject("SELECT id FROM transactions", UUID.class);
		assertThat(delete(phone, purchasePath(purchase), 1).statusCode()).isEqualTo(204);

		assertProblem(complete(id, "150.00", "Tienda Azul"), 409, REVIEWED);

		assertThat(count("transactions")).isZero();
	}

	@Test
	void whatCannotBeRecordedStillWaits() throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		String id = onlyId();
		Object card = cardId(account, 0);

		assertProblem(review(id, completed(account.get("id"), card, "1.00", "Tienda", "2026-12-24")), 409,
				"/problems/transaction-date-out-of-range");
		assertProblem(review(id, completed(account.get("id"), card, "1.00", "Tienda", "2026-12-10")), 409,
				"/problems/transaction-date-out-of-range");
		assertProblem(complete(id, "1.00", "4111 1111 1111 1111"), 400, "/problems/merchant-not-allowed");
		assertProblem(review(id, completed(UUID.randomUUID(), card, "1.00", "Tienda", TODAY)), 404, null);
		jdbc.update("UPDATE credit_accounts SET archived = TRUE");
		assertProblem(complete(id, "1.00", "Tienda"), 409, "/problems/account-archived");
		jdbc.update("UPDATE credit_accounts SET archived = FALSE");

		assertThat(pending()).containsEntry("count", 1L);
		assertThat(count("transactions")).isZero();
		assertThat(complete(id, "1.00", "Tienda").statusCode()).isEqualTo(204);
	}

	@Test
	void theMaximumOfTheDayAlsoCounts() throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		buy(phone, account, 0, "1.00", TODAY, null);
		jdbc.update("""
				INSERT INTO transactions
				SELECT (jsonb_populate_record(t, jsonb_build_object('id', gen_random_uuid(), 'request_id', gen_random_uuid()))).*
				FROM transactions t, generate_series(1, 199)""");

		assertProblem(complete(onlyId(), "1.00", "Tienda"), 409, "/problems/daily-limit-reached");

		assertThat(pending()).containsEntry("count", 1L);
	}

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{\"action\":\"OTHER\"}", "{\"action\":\"COMPLETE\"}", "{\"action\":null}",
			"{\"action\":\"DISCARD\",\"transaction\":{}}", "{\"action\":\"COMPLETE\",\"transaction\":{}}", "amount 1E2", "amount 0.00",
			"amount 1.5", "type OTHERS", "category OTHERS", "no card", "no date" })
	void aWrongRequestChangesNothing(String request) throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		String valid = completed("10.00", "Privado");
		String body = switch (request) {
			case "amount 1E2", "amount 0.00", "amount 1.5" -> valid.replace("10.00", request.substring(7));
			case "type OTHERS", "category OTHERS" ->
				valid.replace("\"}}", "\",\"" + request.split(" ")[0] + "\":\"OTHERS\"}}");
			case "no card" -> valid.replace("\"cardId\":\"" + cardId(account, 0) + "\",", "");
			case "no date" -> valid.replace(",\"date\":\"" + TODAY + "\"", "");
			default -> request;
		};

		HttpResponse<String> response = review(onlyId(), body);

		assertProblem(response, 400, null);
		assertThat(response.body()).doesNotContain("Privado", "OTHER");
		assertThat(pending()).containsEntry("count", 1L);
		assertThat(count("transactions")).isZero();
	}

	@Test
	void anUnknownOneIsNotFound() throws Exception {
		assertProblem(review(UUID.randomUUID().toString(), DISCARD), 404, null);
		assertProblem(complete(UUID.randomUUID().toString(), "1.00", "Tienda"), 404, null);
		HttpResponse<String> unreadable = review("privado", DISCARD);
		assertThat(unreadable.statusCode()).isEqualTo(400);
		assertThat(JSONObjectUtils.parse(unreadable.body())).doesNotContainKey("detail");
	}

	// Discarding.

	@Test
	void aDiscardedOneNoLongerWaitsAndRecordsNothing() throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		String id = onlyId();

		assertThat(review(id, DISCARD).statusCode()).isEqualTo(204);
		assertThat(review(id, DISCARD).statusCode()).as("again").isEqualTo(204);
		assertProblem(complete(id, "150.00", "Tienda Azul"), 409, REVIEWED);

		assertThat(pending()).containsEntry("count", 0L);
		assertThat(count("transactions")).isZero();
	}

	// Resends of what the person resolved.

	@ParameterizedTest
	@CsvSource({ "true, true", "true, false", "false, true", "false, false" })
	void aResendOfAResolvedOneChangesNothing(boolean understood, boolean discarded) throws Exception {
		String text = understood ? UNKNOWN_CARD : "Cargo raro por $80.00 el 23/12/26 11:10:20 AM";
		capture("PENDING", text);
		assertThat((discarded ? review(onlyId(), DISCARD) : complete(onlyId(), "80.00", "Tienda")).statusCode())
			.isEqualTo(204);

		capture(discarded ? "IGNORED" : "RECORDED", text);
		if (understood) {
			capture(discarded ? "IGNORED" : "RECORDED", text.replace(" monto", "  monto"));
		}

		assertThat(pending()).containsEntry("count", 0L);
		assertThat(count("ingestion_events")).isEqualTo(1);
		assertThat(count("transactions")).isEqualTo(discarded ? 0 : 1);
	}

	/** The server stopped before reading it, the person completed it, and then it was sent again. */
	@Test
	void aResendOfOneThatNobodyReadAndThePersonCompletedRecordsNothingElse() throws Exception {
		String text = UNKNOWN_CARD.replace("999", "111");
		jdbc.update("""
				INSERT INTO ingestion_events (id, user_id, source, status, reason, text, created_at)
				VALUES (gen_random_uuid(), ?, 'BANAMEX_APP', 'PENDING', 'NOT_READ', ?, ?)""", phone.user(), text,
				Timestamp.from(NOW));
		assertThat(items(pending()).getFirst()).containsEntry("text", text);
		assertThat(complete(onlyId(), "150.00", "Tienda Azul").statusCode()).isEqualTo(204);

		capture("RECORDED", text);

		assertThat(count("transactions")).isEqualTo(1);
	}

	/** Between the two transactions of a capture it already waits, so the person can be faster. */
	@ParameterizedTest
	@CsvSource({ "RECORDED, 1", "DISCARDED, 0" })
	void whatThePersonResolvedWhileItWasReadStaysLikeThat(String status, int transactions) throws Exception {
		jdbc.execute("CREATE FUNCTION pg_temp_resolve() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN "
				+ "UPDATE ingestion_events SET status = '" + status + "', reason = NULL, transaction_id = "
				+ (transactions == 1 ? "gen_random_uuid()" : "NULL") + "; RETURN NULL; END $$");
		jdbc.execute("CREATE TRIGGER resolves AFTER INSERT ON ingestion_events EXECUTE FUNCTION pg_temp_resolve()");
		try {
			capture(transactions == 1 ? "RECORDED" : "IGNORED", UNKNOWN_CARD.replace("999", "111"));
		}
		finally {
			jdbc.execute("DROP FUNCTION pg_temp_resolve CASCADE");
		}

		assertThat(jdbc.queryForObject("SELECT status FROM ingestion_events", String.class)).isEqualTo(status);
		assertThat(count("transactions")).as("nothing else was recorded").isZero();
	}

	// Who can.

	@Test
	void aClosedSessionNeitherReadsNorResolves() throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		String id = onlyId();
		// The list in memory is empty after a restart, so only the database knows.
		jdbc.update("UPDATE sessions SET revoked_at = now(), revocation_reason = 'SIGNED_OUT'");

		assertThat(get(phone, LoginFlow.INGESTIONS).statusCode()).isEqualTo(401);
		assertThat(review(id, DISCARD).statusCode()).isEqualTo(401);
		assertThat(complete(id, "150.00", "Tienda").statusCode()).isEqualTo(401);

		assertThat(count("ingestion_events WHERE status = 'PENDING'")).isEqualTo(1);
	}

	@Test
	void deletingTheAccountAlsoDeletesWhatWasResolved() throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		complete(onlyId(), "150.00", "Tienda Azul");
		capture("PENDING", "Cargo raro por $80.00");
		review(onlyId(), DISCARD);
		capture("PENDING", "Otro cargo por $80.00");

		assertThat(app().deleteAccount(phone, permission(phone)).statusCode()).isEqualTo(204);

		assertNothingLeft();
	}

	@Test
	void nothingPrivateReachesTheLogs(CapturedOutput output) throws Exception {
		capture("PENDING", UNKNOWN_CARD);
		pending();
		complete(onlyId(), "77.31", "4111 1111 1111 1111");
		review(onlyId(), "{\"action\":\"Privado\"}");
		complete(onlyId(), "77.31", "Privado");
		complete(onlyIdOfAll(), "77.32", "Privado");

		assertThat(output.getAll()).doesNotContain("TIENDA", "Privado", "150.00", "77.31", "77.32", "4111", "012345");
	}

	private String onlyIdOfAll() {
		return jdbc.queryForObject("SELECT id::text FROM ingestion_events", String.class);
	}

	private Map<String, Object> pending() throws Exception {
		return ok(get(phone, LoginFlow.INGESTIONS));
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> items(Map<String, Object> list) {
		return (List<Map<String, Object>>) list.get("notifications");
	}

	private String onlyId() throws Exception {
		assertThat(items(pending())).hasSize(1);
		return (String) items(pending()).getFirst().get("id");
	}

	private List<String> amounts() {
		return jdbc.queryForList("SELECT amount::text FROM transactions", String.class);
	}

	private String completed(String amount, String merchant) {
		return completed(account.get("id"), cardId(account, 0), amount, merchant, TODAY);
	}

	private HttpResponse<String> complete(String id, String amount, String merchant) throws Exception {
		return review(id, completed(amount, merchant));
	}

	private HttpResponse<String> review(String id, String body) throws Exception {
		return post(phone, LoginFlow.REVIEW.replace("{ingestionId}", id), body);
	}

	private void purgeAt(Instant now) {
		transaction.executeWithoutResult(status -> expired.forEach(module -> module.purge(now, 100)));
	}

	private void capture(String result, String text) throws Exception {
		assertThat(app().post(LoginFlow.INGESTIONS, IngestionTests.body(text), token).body())
			.isEqualTo("{\"result\":\"" + result + "\"}");
	}

}
