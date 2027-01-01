package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.nimbusds.jose.util.JSONObjectUtils;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import io.github.ahernandez986.gastos.auth.ExpiredModuleData;
import io.github.ahernandez986.gastos.auth.UnexpectedErrors;
import io.github.ahernandez986.gastos.auth.adapter.FakeGoogle;
import io.github.ahernandez986.gastos.transactions.CapturedPurchases;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.mockito.stubbing.Stubber;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** The notifications over HTTP, with a real database. BanamexParserTests covers the texts. All are invented. */
class IngestionTests extends CreditAccountApi {

	private static final String TODAY = "23/12/26";

	private static final String BOUGHT = purchase("TIENDA AZUL            CIU -", "111", "150.00", TODAY, "012345");

	@MockitoSpyBean
	CapturedPurchases purchases;

	@MockitoSpyBean
	UnexpectedErrors errors;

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

	static String purchase(String merchant, String ending, String amount, String day, String authorization) {
		return "Retiro/Compra %s CLASICA BANAMEX %s monto $ %s el %s 11:10:20 AM. Auto. %s".formatted(merchant, ending,
				amount, day, authorization);
	}

	/** As Banamex writes it. */
	static String day(String date) {
		return LocalDate.parse(date).format(DateTimeFormatter.ofPattern("dd/MM/yy"));
	}

	/** What the person resolved stays 30 days at most, like what was recorded. */
	@Test
	void afterThirtyDaysADiscardedOneIsDeleted() throws Exception {
		assertResult("PENDING", "Texto de $5");
		jdbc.update("UPDATE ingestion_events SET status = 'DISCARDED', reason = NULL");

		assertThat(purge(NOW.plus(Duration.ofDays(30)).minusMillis(1), 100)).isZero();
		assertThat(purge(NOW.plus(Duration.ofDays(30)), 100)).isEqualTo(1);

		assertThat(count("ingestion_events")).isZero();
	}

	static String body(String text) {
		return JSONObjectUtils.toJSONString(Map.of("source", "BANAMEX_APP", "body", text));
	}

	// What is recorded.

	@Test
	void aPurchaseIsRecordedLikeOneMadeByHand() throws Exception {
		HttpResponse<String> response = send(BOUGHT);

		assertThat(response.statusCode()).isEqualTo(200);
		// Nothing of the purchase: whoever has the token cannot read.
		assertThat(response.body()).isEqualTo("{\"result\":\"RECORDED\"}");
		ContractTests.assertResponseMatches(LoginFlow.INGESTIONS, "POST", response);
		Map<String, Object> list = listed(phone, account, "");
		assertThat(transactions(list)).singleElement()
			.satisfies(purchase -> assertThat(purchase).containsEntry("merchant", "TIENDA AZUL")
				.containsEntry("amount", "150.00")
				.containsEntry("date", "2026-12-23")
				.containsEntry("cardId", cardId(account, 0))
				.containsEntry("type", "PURCHASE")
				.doesNotContainKey("category"));
		assertThat(accounts(list(phone)).getFirst()).containsEntry("spent", "150.00");
		assertThat(row()).containsEntry("status", "RECORDED")
			.containsEntry("reason", null)
			.containsEntry("text", BOUGHT)
			.containsEntry("transaction_id", UUID.fromString(id(transactions(list).getFirst())))
			.containsEntry("bank_authorization", "012345");
		assertThat(row().get("operated_at")).hasToString("2026-12-23 11:10:20.0");
	}

	/** The day of the purchase and not the one of its arrival. */
	@Test
	void aLatePurchaseGoesToItsDay() throws Exception {
		assertResult("RECORDED", BOUGHT.replace(TODAY, "12/12/2026"));

		assertThat(jdbc.queryForObject("SELECT date::text FROM transactions", String.class)).isEqualTo("2026-12-12");
	}

	@Test
	void eachCardOfTheAccountIsFound() throws Exception {
		assertResult("RECORDED", BOUGHT.replace("BANAMEX 111", "BANAMEX ADICIONAL222"));

		assertThat(jdbc.queryForObject("SELECT card_id::text FROM transactions", String.class)).isEqualTo(cardId(account, 1));
	}

	/** The bank did charge it, and by hand it is also accepted. */
	@Test
	void anInactiveCardStillRecords() throws Exception {
		jdbc.update("UPDATE cards SET active = FALSE WHERE ending = '111'");

		assertResult("RECORDED", BOUGHT);
	}

	// Resends.

	@Test
	void theSameNotificationIsRecordedOnce() throws Exception {
		assertResult("RECORDED", BOUGHT);
		String before = rows();

		assertResult("RECORDED", BOUGHT);
		// Shortcuts could send its spaces in another way.
		assertResult("RECORDED", BOUGHT.replaceAll(" +", " "));

		assertThat(rows()).isEqualTo(before);
	}

	/** The person deleted it, so a resend does not bring it back. */
	@Test
	void aResendDoesNotRepeatADeletedPurchase() throws Exception {
		assertResult("RECORDED", BOUGHT);
		assertThat(delete(phone, purchasePath(row().get("transaction_id")), 1).statusCode()).isEqualTo(204);

		assertResult("RECORDED", BOUGHT);

		assertThat(count("transactions")).isZero();
	}

	@Test
	void aResendOfAPendingOneStaysPendingOnce() throws Exception {
		String unknownCard = BOUGHT.replace("111", "999");
		assertResult("PENDING", unknownCard);

		assertResult("PENDING", unknownCard);

		assertThat(count("ingestion_events")).isEqualTo(1);
	}

	@Test
	void theSameNotificationAtTheSameTimeIsRecordedOnce() throws Exception {
		assertThat(statuses(8, () -> send(BOUGHT))).containsOnly(200);

		assertThat(count("transactions")).isEqualTo(1);
		assertThat(count("ingestion_events")).isEqualTo(1);
		assertThat(row()).containsEntry("status", "RECORDED");
	}

	/** Bank, card, authorization, amount and day: with one of them different it is another purchase. */
	@ParameterizedTest
	@CsvSource({ "012345, 012346", "012345, 12345", "150.00, 150.01", "BANAMEX 111, BANAMEX 222", "23/12/26, 22/12/26" })
	void anotherPurchaseIsNotAResend(String piece, String other) throws Exception {
		assertResult("RECORDED", BOUGHT);

		assertResult("RECORDED", BOUGHT.replace(piece, other));

		assertThat(count("transactions")).isEqualTo(2);
	}

	/** The last barrier, if the application did not look for it. */
	@Test
	void theDatabaseDoesNotAcceptTheSamePurchaseTwice() throws Exception {
		assertResult("RECORDED", BOUGHT);

		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO ingestion_events
				SELECT gen_random_uuid(), user_id, source, status, reason, text, ending, merchant, amount,
				       operated_at + interval '1 minute', bank_authorization, transaction_id, created_at
				FROM ingestion_events""")).isInstanceOf(DataIntegrityViolationException.class)
			.hasMessageContaining("ingestion_events_same_purchase_idx");
	}

	/** The server stopped after saving the text, and Shortcuts or the person sent it again. */
	@Test
	void aResendReplacesTheCopyThatNobodyRead() throws Exception {
		failWhileReading();
		assertResult("PENDING", BOUGHT);
		whenRecording(doCallRealMethod());
		failedRowSays("NOT_READ");

		assertResult("RECORDED", BOUGHT);

		assertThat(count("ingestion_events")).isEqualTo(1);
		assertThat(count("transactions")).isEqualTo(1);
	}

	/** The same, when the purchase had already been recorded. */
	@Test
	void aResendOfARecordedOneAlsoRemovesTheCopyThatNobodyRead() throws Exception {
		assertResult("RECORDED", BOUGHT);
		insertUnread(BOUGHT);

		assertResult("RECORDED", BOUGHT);

		assertThat(row()).containsEntry("status", "RECORDED");
	}

	@Test
	void aDepositRemovesItsCopiesThatNobodyRead() throws Exception {
		String deposit = "Deposito Cheques M.N. 333 monto $2,000.00 el 23/12/26 11:00:00 AM";
		insertUnread(deposit);

		assertResult("IGNORED", deposit);

		assertThat(count("ingestion_events")).isZero();
	}

	private void insertUnread(String text) throws Exception {
		jdbc.update("""
				INSERT INTO ingestion_events (id, user_id, source, status, reason, text, created_at)
				VALUES (gen_random_uuid(), ?, 'BANAMEX_APP', 'PENDING', 'NOT_READ', ?, ?)""", phone.user(), text,
				java.sql.Timestamp.from(NOW));
	}

	/** With its moment it is the same one. Without it, it could be another purchase. */
	@ParameterizedTest
	@CsvSource({ "Compra rara de $5.00 el 23/12/2026 02:00:00 PM, 1", "Compra rara de $5.00, 2" })
	void anUnknownTextIsRepeatedOnlyWithoutItsMoment(String text, int stored) throws Exception {
		assertResult("PENDING", text);
		assertResult("PENDING", text);
		assertThat(statuses(4, () -> send(text + " bis"))).containsOnly(200);

		assertThat(count("ingestion_events WHERE text NOT LIKE '%bis'")).isEqualTo(stored);
		assertThat(count("ingestion_events WHERE text LIKE '%bis'")).isEqualTo(stored == 1 ? 1 : 4);
		assertThat(count("ingestion_events WHERE reason <> 'UNKNOWN_TEXT'")).isZero();
	}

	// What is ignored.

	@ParameterizedTest
	@ValueSource(strings = { "Tu código de seguridad es 123456", "", "Conoce los beneficios de tu tarjeta" })
	void aTextWithoutAnAmountIsNotStored(String text) throws Exception {
		assertResult("IGNORED", text);

		assertThat(count("ingestion_events")).isZero();
		// So that the person can prove the connection.
		assertThat(jdbc.queryForObject("SELECT last_used_at IS NOT NULL FROM ingestion_tokens", Boolean.class)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = { "Retiro/Compra Cheques M.N. 333 monto $500.00 el 23/12/26 12:00:00 PM. Auto. 12345",
			"Deposito Cheques M.N. 333 monto $2,000.00 el 23/12/26 11:00:00 AM No. Autorizacion 223344. Valida tu saldo." })
	void whatIsNotOfCreditLeavesNothing(String text) throws Exception {
		assertResult("IGNORED", text);

		assertThat(count("ingestion_events")).isZero();
		assertThat(count("transactions")).isZero();
	}

	// What waits for the person.

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			UNKNOWN_CARD        | 111         | 999
			POSSIBLE_WITHDRAWAL | TIENDA AZUL | CAJERO 12
			DATE_OUT_OF_RANGE   | 23/12/26    | 24/12/26
			DATE_OUT_OF_RANGE   | 23/12/26    | 10/12/26
			""")
	void aDoubtfulPurchaseWaitsWithWhatWasRecognized(String reason, String piece, String other) throws Exception {
		assertResult("PENDING", BOUGHT.replace(piece, other));

		assertThat(row()).containsEntry("status", "PENDING")
			.containsEntry("reason", reason)
			.containsEntry("transaction_id", null)
			.containsEntry("ending", piece.equals("111") ? other : "111")
			.containsEntry("merchant", reason.equals("POSSIBLE_WITHDRAWAL") ? other : "TIENDA AZUL");
		assertThat(row().get("amount")).hasToString("150.00");
		assertNothingRecorded();
	}

	@ParameterizedTest
	@ValueSource(strings = { "Compra RECHAZADA de $150.00", "Compra por USD 20 en TIENDA AZUL",
			"CANCELADA compra por $ 150.00 con su tarjeta CLASICA BANAMEX 111 en TIENDA AZUL el 23/12/2026 02:00:00 PM" })
	void anUnknownTextWaits(String text) throws Exception {
		assertResult("PENDING", text);

		assertThat(row()).containsEntry("reason", "UNKNOWN_TEXT").containsEntry("text", text).containsEntry("amount", null);
		assertNothingRecorded();
	}

	@Test
	void anArchivedAccountWaits() throws Exception {
		jdbc.update("UPDATE credit_accounts SET archived = TRUE");

		assertResult("PENDING", BOUGHT);

		assertThat(row()).containsEntry("reason", "ACCOUNT_ARCHIVED");
		assertNothingRecorded();
	}

	@Test
	void anEndingInSeveralAccountsWaitsUnlessOneIsInUse() throws Exception {
		Map<String, Object> other = created(phone, banamex());

		assertResult("PENDING", BOUGHT);
		assertThat(row()).containsEntry("reason", "SEVERAL_CARDS");

		jdbc.update("UPDATE cards SET active = FALSE WHERE id = ?", UUID.fromString(cardId(account, 0)));
		assertResult("RECORDED", BOUGHT.replace("012345", "012346"));
		jdbc.update("UPDATE cards SET active = TRUE");
		jdbc.update("UPDATE credit_accounts SET archived = TRUE WHERE id = ?", UUID.fromString(id(account)));
		assertResult("RECORDED", BOUGHT.replace("012345", "012347"));
		assertThat(jdbc.queryForList("SELECT account_id::text FROM transactions", String.class)).containsExactly(id(other),
				id(other));
	}

	/** The ending of a card of Banorte has 4 digits, but nothing else tells them apart in the table. */
	@Test
	void anAccountOfAnotherBankIsNotUsed() throws Exception {
		jdbc.update("DELETE FROM credit_accounts");
		created(phone, banorte());
		jdbc.update("""
				INSERT INTO cards (id, user_id, account_id, ending, type, created_at)
				SELECT gen_random_uuid(), user_id, id, '111', 'PHYSICAL', created_at FROM credit_accounts""");

		assertResult("PENDING", BOUGHT);

		assertThat(row()).containsEntry("reason", "UNKNOWN_CARD");
	}

	/** It could be the number of a card, which must not outlive the text. */
	@ParameterizedTest
	@CsvSource({ "INVALID_DATA, PAGO, 111", "UNKNOWN_CARD, PAGO, 999", "POSSIBLE_WITHDRAWAL, CAJERO, 111",
			"SEVERAL_CARDS, PAGO, 222" })
	void aMerchantThatIsNotAllowedWaitsWithoutIt(String reason, String start, String ending) throws Exception {
		if (reason.equals("SEVERAL_CARDS")) {
			created(phone, twoCards());
		}

		assertResult("PENDING", BOUGHT.replace("TIENDA AZUL", start + " 4000 0000 0000 0002")
			.replace("BANAMEX 111", "BANAMEX " + ending));

		assertThat(row()).containsEntry("reason", reason).containsEntry("merchant", null);
		assertNothingRecorded();
	}

	@Test
	void aDayWithTooManyMovementsWaits() throws Exception {
		jdbc.update("""
				INSERT INTO transactions (id, user_id, request_id, account_id, amount, merchant, date, created_at)
				SELECT gen_random_uuid(), ?, gen_random_uuid(), ?, 1, 'Inventada', '2026-12-23', ? FROM generate_series(1, 200)""",
				phone.user(), UUID.fromString(id(account)), java.sql.Timestamp.from(NOW));

		assertResult("PENDING", BOUGHT);

		assertThat(row()).containsEntry("reason", "DAILY_LIMIT_REACHED");
	}

	// When something fails.

	@Test
	void ifTheReadingFailsTheTextWaitsAndNothingIsHalfRecorded(CapturedOutput output) throws Exception {
		failWhileReading();

		assertResult("PENDING", BOUGHT);

		failedRowSays("NOT_READ");
		assertThat(row()).containsEntry("text", BOUGHT).containsEntry("amount", null);
		assertNothingRecorded();
		Mockito.verify(errors).report(any(DataAccessResourceFailureException.class));
		assertThat(output).contains("could not be read: " + DataAccessResourceFailureException.class.getName())
			.doesNotContain("invented private text");
	}

	/** What the first transaction saved is already there while the second one runs. */
	@Test
	void theTextIsSavedBeforeItIsRead() throws Exception {
		JdbcTemplate another = new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(
				postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()));
		String[] seen = new String[1];
		whenRecording(doAnswer(call -> {
			seen[0] = another.queryForObject("SELECT reason || ' ' || text FROM ingestion_events", String.class);
			return call.callRealMethod();
		}));

		assertResult("RECORDED", BOUGHT);

		assertThat(seen[0]).isEqualTo("NOT_READ " + BOUGHT);
	}

	// Who can send.

	@Test
	void onlyACaptureTokenThatWorksIsAccepted() throws Exception {
		String random = token.substring("cdg_ing_".length());
		for (String wrong : new String[] { null, "invented", phone.accessToken(), phone.refreshToken(), random,
				"cdg_ing_" + FakeGoogle.random(), token + "x" }) {
			HttpResponse<String> response = app().post(LoginFlow.INGESTIONS, body(BOUGHT), wrong);
			assertThat(response.statusCode()).as(wrong).isEqualTo(401);
			ContractTests.assertResponseMatches(LoginFlow.INGESTIONS, "POST", response);
		}
		app().call("DELETE", LoginFlow.CAPTURE_TOKEN, "", phone.accessToken());
		assertThat(send(BOUGHT).statusCode()).as("revoked").isEqualTo(401);
		assertThat(send("Sin monto").statusCode()).as("revoked, and nothing to store").isEqualTo(401);

		assertThat(count("ingestion_events")).isZero();
		assertNothingRecorded();
	}

	@Test
	void anEmailOutsideTheListRecordsNothing() throws Exception {
		jdbc.update("UPDATE user_identities SET email = 'correo_retirado@gmail.com'");

		assertThat(send(BOUGHT).statusCode()).isEqualTo(401);

		assertThat(count("ingestion_events")).isZero();
	}

	@Test
	void anOlderAcceptedNoticeIsEnough() throws Exception {
		jdbc.update("UPDATE users SET privacy_notice_version = '1'");

		assertResult("RECORDED", BOUGHT);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "{", "[]", "{}", "{\"source\":\"BANAMEX_APP\"}", "{\"body\":\"texto privado $5\"}",
			"{\"source\":\"BANORTE_APP\",\"body\":\"texto privado $5\"}", "{\"source\":0,\"body\":\"texto privado $5\"}",
			"{\"source\":\"BANAMEX_APP\",\"body\":{\"texto\":\"texto privado $5\"}}" })
	void aWrongRequestIsRejectedWithoutRepeatingIt(String request, CapturedOutput output) throws Exception {
		HttpResponse<String> response = app().post(LoginFlow.INGESTIONS, request, token);

		assertProblem(response, 400, null);
		assertThat(response.body() + output).doesNotContain("texto privado");
	}

	@Test
	void theTextHasAMaximum() throws Exception {
		String longest = "$5 " + "ñ".repeat(997);
		assertResult("PENDING", longest);

		assertThat(send(longest + "ñ").statusCode()).isEqualTo(400);
	}

	/** The day of Mexico City, which started at 06:00 UTC. */
	@Test
	void aUserStoresTwoHundredPerDay() throws Exception {
		insertMany(199, NOW.minus(Duration.ofHours(12)));
		insertMany(5, NOW.minus(Duration.ofHours(12)).minusSeconds(1));
		assertResult("PENDING", "Texto de $5");

		HttpResponse<String> rejected = send("Texto de $6");

		assertThat(rejected.statusCode()).isEqualTo(429);
		ContractTests.assertResponseMatches(LoginFlow.INGESTIONS, "POST", rejected);
		assertThat(Long.parseLong(rejected.headers().firstValue("Retry-After").orElseThrow()))
			.isBetween(12 * 3600L, 12 * 3600L + 1);
		assertThat(count("ingestion_events")).isEqualTo(205);
		clock.stopAt(NOW.plus(Duration.ofHours(12)));
		assertResult("PENDING", "Texto de $6");
	}

	// Deleting.

	@Test
	void deletingTheAccountDeletesTheNotifications() throws Exception {
		assertResult("RECORDED", BOUGHT);
		assertResult("PENDING", "Texto de $5");

		assertThat(app().deleteAccount(phone, permission(phone)).statusCode()).isEqualTo(204);

		assertNothingLeft();
	}

	@Test
	void aCaptureAndADeletionAtTheSameTimeLeaveNothing() throws Exception {
		String permission = permission(phone);
		assertThat(inOrder(phone, () -> send(BOUGHT), () -> app().deleteAccount(phone, permission))).first()
			.isEqualTo(200);
		assertNothingLeft();

		Phone again = signIn();
		token = app().captureToken(again, PERSON);
		String another = permission(again);
		assertThat(inOrder(again, () -> app().deleteAccount(again, another), () -> send(BOUGHT))).containsExactly(204, 401);
		assertNothingLeft();
	}

	/** Between the two transactions the account can disappear, or only the token. */
	@ParameterizedTest
	@CsvSource({ "DELETE FROM users, 0", "DELETE FROM ingestion_tokens, 1" })
	void whateverEndsTheTokenHalfwayRecordsNothing(String ending, int left) throws Exception {
		jdbc.execute("CREATE FUNCTION pg_temp_end() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN " + ending
				+ "; RETURN NULL; END $$");
		jdbc.execute("CREATE TRIGGER ends AFTER INSERT ON ingestion_events EXECUTE FUNCTION pg_temp_end()");
		try {
			assertResult("PENDING", BOUGHT);
		}
		finally {
			jdbc.execute("DROP FUNCTION pg_temp_end CASCADE");
		}

		assertNothingRecorded();
		assertThat(count("ingestion_events WHERE reason = 'NOT_READ'")).isEqualTo(1);
		assertThat(count("users")).isEqualTo(left);
	}

	// After 30 days.

	@Test
	void afterThirtyDaysTheTextIsGoneAndThePendingOneKeepsWhatWasRecognized() throws Exception {
		assertResult("RECORDED", BOUGHT);
		assertResult("PENDING", BOUGHT.replace("111", "999"));
		Instant expires = NOW.plus(Duration.ofDays(30));

		assertThat(purge(expires.minusMillis(1), 100)).isZero();
		assertThat(count("ingestion_events WHERE text IS NOT NULL")).isEqualTo(2);

		assertThat(purge(expires, 100)).isEqualTo(2);
		assertThat(row()).containsEntry("status", "PENDING")
			.containsEntry("text", null)
			.containsEntry("bank_authorization", null)
			.containsEntry("merchant", "TIENDA AZUL")
			.containsEntry("ending", "999");
		assertThat(row().get("amount")).hasToString("150.00");
		assertThat(count("transactions")).as("the purchase stays").isEqualTo(1);
		assertThat(purge(expires, 100)).as("nothing else to do").isZero();
	}

	@Test
	void thePurgeGoesInBatchesWithoutWaiting() throws Exception {
		assertResult("RECORDED", BOUGHT);
		insertMany(3, NOW);
		Instant expires = NOW.plus(Duration.ofDays(30));

		assertThat(purge(expires, 2)).isEqualTo(2);
		assertThat(count("ingestion_events WHERE text IS NOT NULL")).isEqualTo(2);
		transaction.executeWithoutResult(status -> {
			jdbc.queryForList("SELECT id FROM ingestion_events FOR UPDATE");
			try (var threads = java.util.concurrent.Executors.newSingleThreadExecutor()) {
				assertThat(threads.submit(() -> purge(expires, 100))).succeedsWithin(Duration.ofSeconds(10)).isEqualTo(0);
			}
		});
		assertThat(purge(expires, 2)).isEqualTo(2);
	}

	@Test
	void nothingPrivateReachesTheLogs(CapturedOutput output) throws Exception {
		assertResult("RECORDED", BOUGHT);
		assertResult("PENDING", BOUGHT.replace("111", "999"));
		assertResult("PENDING", "Texto privado de $77.31");
		failWhileReading();
		assertResult("PENDING", BOUGHT.replace("012345", "887766"));

		assertThat(output.getAll()).doesNotContain("TIENDA", "150.00", "012345", "887766", "77.31", "privado", token,
				token.substring(8), phone.user().toString());
	}

	private int purge(Instant now, int maximum) {
		return transaction.execute(status -> expired.stream().mapToInt(module -> module.purge(now, maximum)).sum());
	}

	private void insertMany(int times, Instant at) throws Exception {
		jdbc.update("""
				INSERT INTO ingestion_events (id, user_id, source, status, reason, text, created_at)
				SELECT gen_random_uuid(), ?, 'BANAMEX_APP', 'PENDING', 'UNKNOWN_TEXT', 'inventado $1', ?
				FROM generate_series(1, ?)""", phone.user(), java.sql.Timestamp.from(at), times);
	}

	/** After the purchase was written, so that only the rollback removes it. */
	private void failWhileReading() {
		whenRecording(doAnswer(call -> {
			call.callRealMethod();
			throw new DataAccessResourceFailureException("invented private text");
		}));
	}

	/** Even to say what it will do, the call needs a transaction. */
	private void whenRecording(Stubber answer) {
		transaction.executeWithoutResult(status -> answer.when(purchases).record(any(), any(), any()));
	}

	private void failedRowSays(String reason) {
		assertThat(row()).containsEntry("status", "PENDING").containsEntry("reason", reason);
	}

	private void assertNothingRecorded() {
		assertThat(count("transactions")).isZero();
	}

	private Map<String, Object> row() {
		return jdbc.queryForMap("SELECT * FROM ingestion_events");
	}

	private String rows() {
		return jdbc.queryForList("SELECT to_jsonb(e)::text FROM ingestion_events e", String.class).toString()
				+ jdbc.queryForList("SELECT to_jsonb(t)::text FROM transactions t", String.class);
	}

	private void assertResult(String result, String text) throws Exception {
		HttpResponse<String> response = send(text);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("{\"result\":\"" + result + "\"}");
	}

	private HttpResponse<String> send(String text) throws Exception {
		return app().post(LoginFlow.INGESTIONS, body(text), token);
	}

}
