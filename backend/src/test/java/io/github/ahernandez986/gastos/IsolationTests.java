package io.github.ahernandez986.gastos;

import static java.util.Map.entry;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;

import com.nimbusds.jose.util.JSONObjectUtils;
import com.nimbusds.jwt.JWTClaimsSet;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import io.github.ahernandez986.gastos.auth.adapter.FakeGoogle;
import io.github.ahernandez986.gastos.auth.application.PurgeExpiredData;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.parser.OpenAPIV3Parser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Nobody reaches the data of another user (API1:2023, BOLA). Every operation of the contract that
 * needs a token must have an attack here, so a new one without it fails. The public ones do not
 * know the user, and the tests of the login cover the secrets that some of them accept.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({ BackendIntegrationTests.Database.class, FakeGoogle.Setup.class })
class IsolationTests {

	private static final String SUB = "100000000000000000001";

	private static final String OTHER_SUB = "100000000000000000002";

	private static final String SESSIONS = "/api/v1/sessions";

	private static final String EVENTS = "/api/v1/security-events";

	private static final String ACCEPTANCE = "/api/v1/me/privacy-acceptance";

	private static final String LOGOUT = "/api/v1/auth/logout";

	private static final String OLD_NOTICE = "invented-0";

	/** Tables without a user_id: the first two are compared in another way, and the rest have no personal data. */
	private static final Set<String> WITHOUT_USER_ID = Set.of("users", "refresh_tokens", "event_publication",
			"flyway_schema_history");

	/** One user with everything that the attacks try to reach. The secrets of a demo are invented. */
	private record Person(boolean demo, String name, String device, Phone phone, String reauthenticationCode,
			String verifier, String permission, UUID request, String captureToken) {
	}

	/** Of today, with the ending that both users have. */
	private static final String CAPTURED = IngestionTests.purchase("TIENDA ROBLE", "111", "35.00",
			IngestionTests.day(LoginFlow.today()), "777001");

	private static final String ACCOUNT = CreditAccountTests.PATH + "/{accountId}";

	private static final String CARD = "/cards/{cardId}";

	private static final String DETAILS = "{\"version\":1,\"alias\":\"Otra\",\"cutoffDay\":5,\"paymentDays\":20}";

	private static final String PURCHASE = TransactionTests.TRANSACTIONS + "/{transactionId}";

	private static final String CUTOFF = ACCOUNT + "/periods/{period}/cutoff";

	private interface Attack {

		void run(Person attacker, Person victim) throws Exception;

	}

	/** What each attack sends, by operation of the contract. */
	private final Map<String, Attack> attacks = new TreeMap<>(Map.ofEntries(
			entry("GET " + LoginFlow.ME, this::readTheProfile),
			entry("DELETE " + LoginFlow.ME, this::deleteTheAccount),
			entry("POST " + ACCEPTANCE, this::acceptTheNotice),
			entry("GET " + SESSIONS, this::listTheSessions),
			entry("DELETE " + SESSIONS + "/{id}", this::closeTheSession),
			entry("POST " + SESSIONS + "/revoke-others", this::closeTheOtherSessions),
			entry("GET " + EVENTS, this::listTheEvents),
			entry("POST " + LOGOUT, this::signOut),
			entry("POST " + LoginFlow.REAUTH, this::askForAReauthentication),
			entry("POST " + LoginFlow.REAUTH_EXCHANGE, this::exchangeTheCode),
			entry("GET " + LoginFlow.CAPTURE_TOKEN, this::readTheCaptureToken),
			entry("POST " + LoginFlow.CAPTURE_TOKEN, this::createACaptureToken),
			entry("DELETE " + LoginFlow.CAPTURE_TOKEN, this::revokeTheCaptureToken),
			entry("POST " + LoginFlow.INGESTIONS, this::captureAPurchase),
			entry("GET " + LoginFlow.INGESTIONS, this::listWhatWaits),
			entry("POST " + LoginFlow.REVIEW, this::reviewANotification),
			entry("GET " + CreditAccountTests.PATH, this::listTheAccounts),
			entry("POST " + CreditAccountTests.PATH, this::createAnAccount),
			entry("POST " + CreditAccountTests.PREVIEW, this::previewAnAccount),
			entry("PUT " + ACCOUNT, change(DETAILS, 200)), entry("DELETE " + ACCOUNT, change("", 204)),
			entry("POST " + ACCOUNT + "/preview", change("{\"cutoffDay\":5,\"paymentDays\":20}", 200)),
			entry("PUT " + ACCOUNT + "/archived", change("{\"version\":1,\"archived\":true}", 200)),
			entry("POST " + ACCOUNT + "/cards", this::addACard),
			entry("PUT " + ACCOUNT + CARD,
					change("{\"version\":1,\"ending\":\"333\",\"type\":\"VIRTUAL\",\"active\":true}", 200)),
			entry("DELETE " + ACCOUNT + CARD, change("", 200)),
			entry("GET " + ACCOUNT + "/summary", this::summarizeAnAccount),
			entry("PUT " + CUTOFF, this::changeACutoff), entry("DELETE " + CUTOFF, this::changeACutoff),
			entry("POST " + TransactionTests.TRANSACTIONS, this::recordAPurchase),
			entry("GET " + TransactionTests.TRANSACTIONS, this::listThePurchases),
			entry("GET " + PURCHASE, this::readAPurchase), entry("PUT " + PURCHASE, this::editAPurchase),
			entry("PUT " + PURCHASE + "/period", this::moveAPurchase),
			entry("PUT " + PURCHASE + "/installment-plan", this::changeThePlan),
			entry("DELETE " + PURCHASE + "/installment-plan", this::changeThePlan),
			entry("DELETE " + PURCHASE, this::deleteAPurchase)));

	/** The operations that the current attack sent with the data of the victim. */
	private final Set<String> attacked = new TreeSet<>();

	private String currentAttack;

	/** What no answer to the attacker can contain. */
	private final Set<String> secretsOfTheVictim = new TreeSet<>();

	/** It could delete rows while these tests compare them. */
	@MockitoBean
	PurgeExpiredData purge;

	@LocalServerPort
	int port;

	@Autowired
	FakeGoogle google;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void everyOperationWithATokenHasAnAttack() {
		Set<String> withToken = new TreeSet<>();
		new OpenAPIV3Parser().read("../api/openapi.yaml")
			.getPaths()
			.forEach((path, item) -> item.readOperationsMap().forEach((method, operation) -> {
				if (needsAToken(operation)) {
					withToken.add(method + " " + path);
				}
			}));

		assertThat(attacks.keySet()).isEqualTo(withToken);
	}

	/** A new table without a user_id must say here how its rows are compared. */
	@Test
	void everyTableIsCompared() {
		assertThat(jdbc.queryForList("""
				SELECT table_name FROM information_schema.tables
				WHERE table_schema = 'public' AND table_type = 'BASE TABLE'""", String.class))
			.filteredOn(table -> !tablesWithUserId().contains(table))
			.containsExactlyInAnyOrderElementsOf(WITHOUT_USER_ID);
	}

	@ParameterizedTest(name = "attacker is a demo: {0}, victim is a demo: {1}")
	@CsvSource({ "false, false", "true, false", "false, true", "true, true" })
	void nobodyReachesTheDataOfAnother(boolean attackerIsDemo, boolean victimIsDemo) throws Exception {
		for (var attack : attacks.entrySet()) {
			jdbc.execute("TRUNCATE users, security_events, credit_accounts, transactions, ingestion_events CASCADE");
			Person attacker = person(attackerIsDemo, SUB, FakeGoogle.EMAIL, "Persona Propia", "Atacante");
			Person victim = person(victimIsDemo, OTHER_SUB, FakeGoogle.OTHER_EMAIL, "Persona Ajena", "Victima");
			// Only the victim: some changes need an account without transactions.
			assertThat(buy(victim, UUID.randomUUID(), accountOf(victim), cardOf(victim)).statusCode()).isEqualTo(201);
			assertThat(edit(victim, purchaseOf(victim), 1, accountOf(victim), cardOf(victim)).statusCode()).isEqualTo(200);
			assertThat(refund(victim, purchaseOf(victim), accountOf(victim), cardOf(victim)).statusCode()).isEqualTo(201);
			jdbc.update("INSERT INTO statement_cutoffs SELECT user_id, id, 1, starts_on FROM credit_accounts WHERE user_id = ?",
					victim.phone().user());
			// So that its installments would also show in the totals of someone else.
			jdbc.update("UPDATE transactions SET installments = 3 WHERE user_id = ? AND type = 'PURCHASE'",
					victim.phone().user());
			// The attacker captures a purchase of the same merchant.
			jdbc.update("""
					UPDATE transactions SET category = 'TRAVEL', merchant_key = 'TIENDA ROBLE', category_chosen_at = now()
					WHERE user_id = ? AND type = 'PURCHASE'""", victim.phone().user());
			if (!victimIsDemo) {
				assertThat(app().post(LoginFlow.INGESTIONS, IngestionTests.body(CAPTURED), victim.captureToken()).body())
					.contains("RECORDED");
				// Only one purchase in the account, as the attacks expect.
				jdbc.update("DELETE FROM transactions WHERE user_id = ? AND amount = 35", victim.phone().user());
			}
			// A demo cannot capture, but nobody should reach what it had.
			leavePending(victim);
			jdbc.update("UPDATE users SET privacy_notice_version = ? WHERE NOT is_demo", OLD_NOTICE);
			Map<String, List<String>> before = rowsOf(victim);
			rememberSecrets(victim, before);
			attacked.clear();
			currentAttack = attack.getKey();

			attack.getValue().run(attacker, victim);

			assertThat(attacked).as("what the attack sent").containsExactly(attack.getKey());
			assertThat(rowsOf(victim)).as(attack.getKey()).isEqualTo(before);
			// A session closed only in memory would leave the rows as they were.
			assertThat(call("GET", LoginFlow.ME, victim).statusCode()).as(attack.getKey()).isEqualTo(200);
			assertThat(app().post(LoginFlow.REFRESH, LoginFlow.refreshBody(victim.phone().refreshToken()), null)
				.statusCode()).as(attack.getKey()).isEqualTo(200);
		}
	}

	// The attacks. Each one also checks that the operation works for its own user.

	private void readTheProfile(Person attacker, Person victim) throws Exception {
		Map<String, Object> profile = JSONObjectUtils.parse(read(LoginFlow.ME, attacker, victim));

		assertThat(profile).containsEntry("demo", attacker.demo());
		assertThat(profile.get("name")).isEqualTo(attacker.name());
		assertThat(profile.get("email")).isEqualTo(attacker.demo() ? null : FakeGoogle.EMAIL);
	}

	private void listTheSessions(Person attacker, Person victim) throws Exception {
		assertThat(read(SESSIONS, attacker, victim)).contains(attacker.phone().session().toString());
	}

	private void listTheEvents(Person attacker, Person victim) throws Exception {
		assertThat(read(EVENTS, attacker, victim)).contains(attacker.device());
	}

	private String read(String path, Person attacker, Person victim) throws Exception {
		HttpResponse<String> response = attack("GET", path, "", attacker, victim);
		assertThat(response.statusCode()).isEqualTo(200);
		return response.body();
	}

	private void closeTheSession(Person attacker, Person victim) throws Exception {
		UUID unknown = UUID.randomUUID();
		UUID foreign = victim.phone().session();

		HttpResponse<String> ofTheVictim = attack("DELETE", SESSIONS + "/{id}", "", attacker, victim);
		HttpResponse<String> ofNobody = call("DELETE", SESSIONS + "/" + unknown, attacker);

		assertThat(ofTheVictim.statusCode()).isEqualTo(404);
		assertThat(ofNobody.statusCode()).isEqualTo(404);
		// The answer does not reveal that the session exists.
		assertThat(ofTheVictim.body().replace(foreign.toString(), "id"))
			.isEqualTo(ofNobody.body().replace(unknown.toString(), "id"));
		ContractTests.assertResponseMatches(SESSIONS + "/" + foreign, ofTheVictim);
		assertThat(call("DELETE", SESSIONS + "/" + attacker.phone().session(), attacker).statusCode()).isEqualTo(204);
	}

	private void closeTheOtherSessions(Person attacker, Person victim) throws Exception {
		assertThat(attack("POST", SESSIONS + "/revoke-others", "", attacker, victim).statusCode()).isEqualTo(204);

		assertThat(call("GET", SESSIONS, attacker).body()).contains(attacker.phone().session().toString())
			.doesNotContain(attacker.device() + " 2");
	}

	private void signOut(Person attacker, Person victim) throws Exception {
		assertThat(attack("POST", LOGOUT, "", attacker, victim).statusCode()).isEqualTo(204);

		assertThat(call("GET", LoginFlow.ME, attacker).statusCode()).isEqualTo(401);
	}

	private void acceptTheNotice(Person attacker, Person victim) throws Exception {
		HttpResponse<String> response = attack("POST", ACCEPTANCE, "{\"version\":\"" + LoginFlow.NOTICE + "\"}",
				attacker, victim);

		assertThat(response.statusCode()).isEqualTo(attacker.demo() ? 403 : 204);
		assertThat(jdbc.queryForObject("SELECT privacy_notice_version FROM users WHERE id = ?", String.class,
				attacker.phone().user())).isEqualTo(attacker.demo() ? null : LoginFlow.NOTICE);
	}

	private void askForAReauthentication(Person attacker, Person victim) throws Exception {
		assertThat(attack("POST", LoginFlow.REAUTH, app().reauthenticationBody(), attacker, victim).statusCode())
			.isEqualTo(attacker.demo() ? 403 : 200);
	}

	/** The attacker even has the verifier. */
	private void exchangeTheCode(Person attacker, Person victim) throws Exception {
		String body = "{\"code\":\"%s\",\"codeVerifier\":\"%s\"}";

		assertThat(attack("POST", LoginFlow.REAUTH_EXCHANGE,
				body.formatted(victim.reauthenticationCode(), victim.verifier()), attacker, victim)
			.statusCode()).isEqualTo(attacker.demo() ? 403 : 400);
		assertThat(app()
			.exchangeReauthentication(attacker.phone(), attacker.reauthenticationCode(), attacker.verifier())
			.statusCode()).isEqualTo(attacker.demo() ? 403 : 200);
	}

	private void deleteTheAccount(Person attacker, Person victim) throws Exception {
		assertThat(attack("DELETE", LoginFlow.ME, "", attacker, victim).statusCode()).isEqualTo(403);

		assertThat(call("GET", LoginFlow.ME, attacker).statusCode()).isEqualTo(200);
		assertThat(app().deleteAccount(attacker.phone(), attacker.permission()).statusCode())
			.isEqualTo(attacker.demo() ? 403 : 204);
	}

	private void readTheCaptureToken(Person attacker, Person victim) throws Exception {
		String body = read(LoginFlow.CAPTURE_TOKEN, attacker, victim);

		assertThat(body.contains(attacker.device())).as(body).isEqualTo(!attacker.demo());
	}

	/** With the permission of the victim, and then with their own. */
	private void createACaptureToken(Person attacker, Person victim) throws Exception {
		assertThat(attack("POST", LoginFlow.CAPTURE_TOKEN, "", attacker, victim).statusCode()).isEqualTo(403);

		assertThat(app().createCaptureToken(attacker.phone(), attacker.permission()).statusCode())
			.isEqualTo(attacker.demo() ? 403 : 201);
	}

	private void revokeTheCaptureToken(Person attacker, Person victim) throws Exception {
		assertThat(attack("DELETE", LoginFlow.CAPTURE_TOKEN, "", attacker, victim).statusCode()).isEqualTo(204);

		assertThat(rows("ingestion_tokens", "user_id = ?", attacker.phone().user())).isEmpty();
	}

	/** The capture token of the attacker, with the card of the victim and even with the same purchase. */
	private void captureAPurchase(Person attacker, Person victim) throws Exception {
		assertThat(attack("POST", LoginFlow.INGESTIONS, IngestionTests.body(CAPTURED), attacker, victim).statusCode())
			.as("an access token").isEqualTo(401);
		if (attacker.demo()) {
			return;
		}
		jdbc.update("UPDATE cards SET ending = '222' WHERE user_id = ?", attacker.phone().user());

		HttpResponse<String> ofTheirCard = app().post(LoginFlow.INGESTIONS, IngestionTests.body(CAPTURED),
				attacker.captureToken());

		assertThat(ofTheirCard.body()).isEqualTo("{\"result\":\"PENDING\"}");
		assertThat(jdbc.queryForList("SELECT reason FROM ingestion_events WHERE user_id = ?", String.class,
				attacker.phone().user())).containsExactly("UNKNOWN_CARD");
		assertThat(rows("transactions", "user_id = ?", attacker.phone().user())).isEmpty();
		HttpResponse<String> own = app().post(LoginFlow.INGESTIONS,
				IngestionTests.body(CAPTURED.replace("BANAMEX 111", "BANAMEX 222")), attacker.captureToken());
		// The same card, amount, merchant and day as the purchase of the victim. With it, the reason would be its refund.
		String cancelled = "CANCELADA compra por $ %s con su tarjeta CLASICA BANAMEX 111 en %s el %s 11:59:59 PM"
			.formatted(jdbc.queryForObject("SELECT amount FROM transactions WHERE id = ?", BigDecimal.class, purchaseOf(victim)),
					jdbc.queryForObject("SELECT merchant FROM transactions WHERE id = ?", String.class, purchaseOf(victim)),
					IngestionTests.day(LoginFlow.today()));
		jdbc.update("UPDATE cards SET ending = '111' WHERE user_id = ?", attacker.phone().user());
		assertThat(app().post(LoginFlow.INGESTIONS, IngestionTests.body(cancelled), attacker.captureToken()).body())
			.isEqualTo("{\"result\":\"PENDING\"}");
		assertThat(jdbc.queryForList("SELECT reason FROM ingestion_events WHERE user_id = ? AND type = 'CANCELLATION'",
				String.class, attacker.phone().user())).containsExactly("PURCHASE_NOT_FOUND");
		assertThat(own.body()).isEqualTo("{\"result\":\"RECORDED\"}");
		assertThat(rows("transactions", "user_id = ?", attacker.phone().user())).singleElement()
			.satisfies(row -> assertThat(JSONObjectUtils.parse(row)).as("the category that the victim chose")
				.containsEntry("merchant_key", "TIENDA ROBLE")
				.containsEntry("category", null));
	}

	private void listWhatWaits(Person attacker, Person victim) throws Exception {
		leavePending(attacker);

		String own = read(LoginFlow.INGESTIONS, attacker, victim);

		assertThat(own).contains("\"count\":1,", "\"knownAmount\":\"77.00\"", pendingOf(attacker).toString(),
				attacker.device()).doesNotContain(victim.device());
	}

	/** To discard it, to complete it in their own account, and their own one in the account of the victim. */
	private void reviewANotification(Person attacker, Person victim) throws Exception {
		leavePending(attacker);
		String discard = "{\"action\":\"DISCARD\"}";
		assertUnknownNotification(attack("POST", LoginFlow.REVIEW, discard, attacker, victim), discard, attacker);
		String complete = completed(accountOf(attacker), cardOf(attacker));
		assertUnknownNotification(call("POST", reviewPath(pendingOf(victim)), complete, attacker), complete, attacker);
		String own = reviewPath(pendingOf(attacker));

		for (String body : List.of(completed(accountOf(victim), cardOf(victim)),
				completed(accountOf(attacker), cardOf(victim)))) {
			HttpResponse<String> ofTheirs = call("POST", own, body, attacker);
			HttpResponse<String> ofNobody = call("POST", own, completed(UUID.randomUUID(), UUID.randomUUID()), attacker);
			assertThat(List.of(ofTheirs.statusCode(), ofNobody.statusCode())).containsExactly(404, 404);
			assertThat(ofTheirs.body()).isEqualTo(ofNobody.body());
		}
		assertThat(rows("transactions", "user_id = ? AND amount = 77", attacker.phone().user())).isEmpty();

		assertThat(call("POST", own, complete, attacker).statusCode()).isEqualTo(204);
		assertThat(rows("transactions", "user_id = ? AND amount = 77", attacker.phone().user())).hasSize(1);
	}

	private void assertUnknownNotification(HttpResponse<String> ofTheVictim, String body, Person attacker)
			throws Exception {
		HttpResponse<String> ofNobody = call("POST", reviewPath(UUID.randomUUID()), body, attacker);

		assertThat(List.of(ofTheVictim.statusCode(), ofNobody.statusCode())).containsExactly(404, 404);
		assertThat(withoutInstance(ofTheVictim)).isEqualTo(withoutInstance(ofNobody));
		ContractTests.assertResponseMatches(ofTheVictim.request().uri().getPath(), "POST", ofTheVictim);
	}

	private static String completed(UUID account, UUID card) {
		return PendingTests.completed(account, card, "77.00", "Otra", LoginFlow.today());
	}

	private static String reviewPath(UUID notification) {
		return LoginFlow.REVIEW.replace("{ingestionId}", notification.toString());
	}

	/** The merchant is the name of the device, which is a secret of the victim. */
	private void leavePending(Person person) throws Exception {
		jdbc.update("""
				INSERT INTO ingestion_events (id, user_id, source, status, reason, merchant, amount, created_at)
				VALUES (?, ?, 'BANAMEX_APP', 'PENDING', 'UNKNOWN_CARD', ?, 77, now())""", UUID.randomUUID(),
				person.phone().user(), person.device());
	}

	private UUID pendingOf(Person person) throws Exception {
		return jdbc.queryForObject("SELECT id FROM ingestion_events WHERE user_id = ? AND status = 'PENDING'", UUID.class,
				person.phone().user());
	}

	private void listTheAccounts(Person attacker, Person victim) throws Exception {
		assertThat(read(CreditAccountTests.PATH, attacker, victim)).contains(attacker.device());
	}

	/** Even with the request of the victim, the attacker only creates and reads their own account. */
	private void createAnAccount(Person attacker, Person victim) throws Exception {
		HttpResponse<String> response = attack("POST", CreditAccountTests.PATH,
				CreditAccountTests.banamex(victim.request(), LoginFlow.today()), attacker, victim);

		assertThat(response.statusCode()).isEqualTo(201);
		assertThat(jdbc.queryForList("SELECT user_id FROM credit_accounts WHERE request_id = ?", UUID.class,
				victim.request()))
			.containsExactlyInAnyOrder(attacker.phone().user(), victim.phone().user());
	}

	private void previewAnAccount(Person attacker, Person victim) throws Exception {
		assertThat(attack("POST", CreditAccountTests.PREVIEW,
				"{\"bank\":\"BANAMEX\",\"cutoffDay\":10,\"paymentDays\":20}", attacker, victim)
			.statusCode()).isEqualTo(200);
	}

	/** An account of the victim, and their card inside an account of the attacker, are both unknown. */
	private Attack change(String body, int success) {
		return (attacker, victim) -> {
			String operation = currentAttack;
			String method = operation.split(" ")[0];
			String path = operation.split(" ")[1];
			UUID account = accountOf(attacker);
			assertUnknown(attack(method, path, body, attacker, victim), method, path, body, attacker);
			if (path.contains(CARD)) {
				HttpResponse<String> ofTheirCard = call(method,
						at(path, account, cardOf(victim)), body, attacker);
				assertThat(ofTheirCard.statusCode()).isEqualTo(404);
				// So that it is not the last one.
				call("POST", at(ACCOUNT + "/cards", account, null),
						"{\"version\":1,\"ending\":\"999\",\"type\":\"VIRTUAL\"}", attacker);
			}
			String own = path.contains(CARD) ? body.replace(":1,", ":2,") : body;
			String address = at(path, account, cardOf(attacker));

			assertThat(call(method, path.contains(CARD) ? address.replace("version=1", "version=2") : address, own,
					attacker)
				.statusCode()).as(operation).isEqualTo(success);
		};
	}

	/** Of an account that started months ago, because only a closed period can change. */
	private void changeACutoff(Person attacker, Person victim) throws Exception {
		String method = currentAttack.split(" ")[0];
		String body = method.equals("PUT") ? "{\"version\":1,\"cutoff\":\"%s\"}" : "";
		String sent = body.formatted(LoginFlow.today());
		assertUnknown(attack(method, CUTOFF, sent, attacker, victim), method, CUTOFF, sent, attacker);
		startMonthsAgo(attacker);
		String own = body.formatted(cutoffOf(attacker));

		HttpResponse<String> response = call(method, at(CUTOFF, accountOf(attacker), null), own, attacker);

		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		assertThat(response.body()).doesNotContain(secretsOfTheVictim);
	}

	/** Of a purchase that the attacker made near a cutoff that they confirmed. */
	private void moveAPurchase(Person attacker, Person victim) throws Exception {
		String body = "{\"version\":2,\"moved\":true}";
		HttpResponse<String> ofTheVictim = attack("PUT", PURCHASE + "/period", body, attacker, victim);
		HttpResponse<String> ofNobody = call("PUT", purchasePath(UUID.randomUUID()) + "/period", body, attacker);
		assertThat(List.of(ofTheVictim.statusCode(), ofNobody.statusCode())).containsExactly(404, 404);
		assertThat(withoutInstance(ofTheVictim)).isEqualTo(withoutInstance(ofNobody));
		startMonthsAgo(attacker);
		String cutoff = cutoffOf(attacker);
		assertThat(call("PUT", at(CUTOFF, accountOf(attacker), null),
				"{\"version\":1,\"cutoff\":\"" + cutoff + "\"}", attacker).statusCode()).isEqualTo(200);
		assertThat(call("POST", TransactionTests.TRANSACTIONS, TransactionTests.purchase(UUID.randomUUID(),
				accountOf(attacker), cardOf(attacker), cutoff), attacker).statusCode()).isEqualTo(201);

		assertThat(call("PUT", purchasePath(purchaseOf(attacker)) + "/period", body.replace("2", "1"), attacker)
			.statusCode()).isEqualTo(200);
	}

	private void startMonthsAgo(Person person) {
		UUID user = userOf(person);
		jdbc.update("UPDATE credit_accounts SET starts_on = starts_on - 80 WHERE user_id = ?", user);
		jdbc.update("UPDATE cutoff_rules SET first_month = first_month - interval '3 months' WHERE user_id = ?", user);
	}

	/** Of the first period. */
	private String cutoffOf(Person person) throws Exception {
		Map<?, ?> list = JSONObjectUtils
			.parse(call("GET", TransactionTests.TRANSACTIONS + "?period=1&accountId=" + accountOf(person), person).body());
		return (String) ((Map<?, ?>) list.get("period")).get("cutoff");
	}

	private static UUID userOf(Person person) {
		return CreditAccountApi.userOf(person.phone());
	}

	/** Also with the card of the victim as the one to replace. */
	private void addACard(Person attacker, Person victim) throws Exception {
		String body = "{\"version\":1,\"ending\":\"333\",\"type\":\"VIRTUAL\"}";
		String replacing = body.replace("}", ",\"replaces\":\"%s\"}");
		String own = at(ACCOUNT + "/cards", accountOf(attacker), null);

		assertUnknown(attack("POST", ACCOUNT + "/cards", body, attacker, victim), "POST", ACCOUNT + "/cards", body,
				attacker);
		assertThat(call("POST", own, replacing.formatted(cardOf(victim)), attacker).statusCode()).isEqualTo(404);

		assertThat(call("POST", own, replacing.formatted(cardOf(attacker)), attacker).statusCode()).isEqualTo(201);
	}

	/**
	 * In the account of the victim, and in the one of the attacker with the card of the victim. With the
	 * request of the victim, the attacker only records and reads their own purchase.
	 */
	private void recordAPurchase(Person attacker, Person victim) throws Exception {
		String path = TransactionTests.TRANSACTIONS;
		String inTheirAccount = TransactionTests.purchase(UUID.randomUUID(), accountOf(victim), cardOf(victim),
				LoginFlow.today());
		assertUnknown(attack("POST", path, inTheirAccount, attacker, victim), "POST", path,
				TransactionTests.purchase(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), LoginFlow.today()),
				attacker);
		HttpResponse<String> withTheirCard = buy(attacker, UUID.randomUUID(), accountOf(attacker), cardOf(victim));
		assertUnknown(withTheirCard, "POST", path, TransactionTests.purchase(UUID.randomUUID(), accountOf(attacker),
				UUID.randomUUID(), LoginFlow.today()), attacker);
		HttpResponse<String> ofTheirPurchase = refund(attacker, purchaseOf(victim), accountOf(attacker), cardOf(attacker));
		assertThat(ofTheirPurchase.body()).doesNotContain(secretsOfTheVictim);
		HttpResponse<String> ofNobody = refund(attacker, UUID.randomUUID(), accountOf(attacker), cardOf(attacker));
		assertThat(List.of(ofTheirPurchase.statusCode(), ofNobody.statusCode())).containsExactly(404, 404);
		assertThat(withoutInstance(ofTheirPurchase)).isEqualTo(withoutInstance(ofNobody));
		UUID request = jdbc.queryForObject("SELECT request_id FROM transactions WHERE account_id = ? AND type = 'PURCHASE'",
				UUID.class, accountOf(victim));

		HttpResponse<String> own = buy(attacker, request, accountOf(attacker), cardOf(attacker));

		assertThat(own.statusCode()).isEqualTo(201);
		assertThat(own.body()).doesNotContain(secretsOfTheVictim);
		assertThat(jdbc.queryForList("SELECT user_id FROM transactions WHERE request_id = ?", UUID.class, request))
			.containsExactlyInAnyOrder(attacker.phone().user(), victim.phone().user());
		assertThat(call("GET", CreditAccountTests.PATH, attacker).body()).contains("\"spent\":\"142.00\"")
			.doesNotContain(secretsOfTheVictim);
	}

	private void summarizeAnAccount(Person attacker, Person victim) throws Exception {
		String path = ACCOUNT + "/summary";
		assertUnknown(attack("GET", path, "", attacker, victim), "GET", path, "", attacker);
		assertThat(buy(attacker, UUID.randomUUID(), accountOf(attacker), cardOf(attacker)).statusCode()).isEqualTo(201);
		// If the rows of the victim were in the account of the attacker, they would still not count.
		jdbc.update("UPDATE transactions SET account_id = ? WHERE account_id = ?", accountOf(attacker),
				accountOf(victim));
		String own = call("GET", at(path, accountOf(attacker), null), attacker).body();
		jdbc.update("UPDATE transactions SET account_id = ? WHERE user_id = ? AND account_id = ?", accountOf(victim),
				victim.phone().user(), accountOf(attacker));
		assertThat(own).contains(purchaseOf(attacker).toString(), "\"spent\":\"142.00\"")
			.doesNotContain(secretsOfTheVictim);
	}

	/** Of the account of the victim, and of their card in the one of the attacker. */
	private void listThePurchases(Person attacker, Person victim) throws Exception {
		String path = TransactionTests.TRANSACTIONS;
		assertThat(buy(attacker, UUID.randomUUID(), accountOf(attacker), cardOf(attacker)).statusCode()).isEqualTo(201);

		HttpResponse<String> ofTheirAccount = attack("GET", path, "", attacker, victim);

		String query = path + "?accountId=";
		HttpResponse<String> ofNobody = call("GET", query + UUID.randomUUID(), attacker);
		assertThat(ofTheirAccount.statusCode()).isEqualTo(404);
		assertThat(ofNobody.statusCode()).isEqualTo(404);
		assertThat(withoutInstance(ofTheirAccount)).isEqualTo(withoutInstance(ofNobody));
		assertThat(call("GET", query + accountOf(attacker) + "&cardId=" + cardOf(victim), attacker).statusCode())
			.isEqualTo(404);
		// If the rows of the victim were in the account of the attacker, they would still not be listed.
		jdbc.update("UPDATE transactions SET account_id = ? WHERE account_id = ?", accountOf(attacker),
				accountOf(victim));
		String own = call("GET", query + accountOf(attacker), attacker).body();
		jdbc.update("UPDATE transactions SET account_id = ? WHERE user_id = ? AND account_id = ?", accountOf(victim),
				victim.phone().user(), accountOf(attacker));
		assertThat(own).contains(purchaseOf(attacker).toString(), "\"count\":1,", "\"spent\":\"142.00\"")
			.doesNotContain(secretsOfTheVictim);
	}

	private void readAPurchase(Person attacker, Person victim) throws Exception {
		assertUnknownPurchase(attack("GET", PURCHASE, "", attacker, victim), "GET", "", attacker);

		assertThat(buy(attacker, UUID.randomUUID(), accountOf(attacker), cardOf(attacker)).statusCode()).isEqualTo(201);
		assertThat(call("GET", purchasePath(purchaseOf(attacker)), attacker).statusCode()).isEqualTo(200);
		assertUnknownPurchase(call("GET", purchasePath(refundOf(victim)), attacker), "GET", "", attacker);
	}

	/** Also their own purchase, into the account or with the card of the victim. */
	private void editAPurchase(Person attacker, Person victim) throws Exception {
		String body = changes(2, accountOf(attacker), cardOf(attacker), "Otra");
		assertUnknownPurchase(attack("PUT", PURCHASE, body, attacker, victim), "PUT", body, attacker);
		assertUnknownPurchase(call("PUT", purchasePath(refundOf(victim)), body, attacker), "PUT", body, attacker);
		assertThat(buy(attacker, UUID.randomUUID(), accountOf(attacker), cardOf(attacker)).statusCode()).isEqualTo(201);
		UUID own = purchaseOf(attacker);

		assertThat(edit(attacker, own, 1, accountOf(victim), cardOf(victim)).statusCode()).isEqualTo(404);
		assertThat(edit(attacker, own, 1, accountOf(attacker), cardOf(victim)).statusCode()).isEqualTo(404);

		assertThat(edit(attacker, own, 1, accountOf(attacker), cardOf(attacker)).statusCode()).isEqualTo(200);
	}

	private void changeThePlan(Person attacker, Person victim) throws Exception {
		String method = currentAttack.split(" ")[0];
		String plan = "/installment-plan";
		String body = method.equals("PUT") ? "{\"version\":2,\"months\":3}" : "";
		HttpResponse<String> ofTheVictim = attack(method, PURCHASE + plan, body, attacker, victim);
		HttpResponse<String> ofNobody = call(method, purchasePath(UUID.randomUUID()) + plan + "?version=2", body, attacker);
		assertThat(List.of(ofTheVictim.statusCode(), ofNobody.statusCode())).containsExactly(404, 404);
		assertThat(withoutInstance(ofTheVictim)).isEqualTo(withoutInstance(ofNobody));
		assertThat(buy(attacker, UUID.randomUUID(), accountOf(attacker), cardOf(attacker)).statusCode()).isEqualTo(201);

		HttpResponse<String> own = call(method, purchasePath(purchaseOf(attacker)) + plan + "?version=1",
				body.replace("2", "1"), attacker);

		assertThat(own.statusCode()).as(own.body()).isEqualTo(200);
		assertThat(own.body()).doesNotContain(secretsOfTheVictim);
	}

	private void deleteAPurchase(Person attacker, Person victim) throws Exception {
		assertUnknownPurchase(attack("DELETE", PURCHASE, "", attacker, victim), "DELETE", "", attacker);
		assertUnknownPurchase(call("DELETE", purchasePath(refundOf(victim)) + "?version=1", attacker), "DELETE", "",
				attacker);

		assertThat(buy(attacker, UUID.randomUUID(), accountOf(attacker), cardOf(attacker)).statusCode()).isEqualTo(201);
		assertThat(call("DELETE", purchasePath(purchaseOf(attacker)) + "?version=1", attacker).statusCode())
			.isEqualTo(204);
	}

	private void assertUnknownPurchase(HttpResponse<String> ofTheVictim, String method, String body, Person attacker)
			throws Exception {
		HttpResponse<String> ofNobody = call(method, purchasePath(UUID.randomUUID()) + "?version=2", body, attacker);

		assertThat(ofTheVictim.statusCode()).isEqualTo(404);
		assertThat(ofNobody.statusCode()).isEqualTo(404);
		assertThat(withoutInstance(ofTheVictim)).isEqualTo(withoutInstance(ofNobody));
		ContractTests.assertResponseMatches(ofTheVictim.request().uri().getPath(), ofTheVictim);
	}

	private HttpResponse<String> edit(Person person, UUID purchase, int version, UUID account, UUID card)
			throws Exception {
		return call("PUT", purchasePath(purchase), changes(version, account, card, person.device() + " 3"), person);
	}

	private static String changes(int version, UUID account, UUID card, String merchant) {
		return TransactionEditTests.changes(version, account, card, "142.00", merchant, LoginFlow.today());
	}

	private static String purchasePath(UUID purchase) {
		return PURCHASE.replace("{transactionId}", purchase.toString());
	}

	private UUID purchaseOf(Person person) throws Exception {
		return jdbc.queryForObject("SELECT id FROM transactions WHERE account_id = ? AND type = 'PURCHASE'", UUID.class,
				accountOf(person));
	}

	private UUID refundOf(Person person) throws Exception {
		return jdbc.queryForObject("SELECT id FROM transactions WHERE account_id = ? AND type = 'REFUND'", UUID.class,
				accountOf(person));
	}

	private HttpResponse<String> refund(Person person, UUID purchase, UUID account, UUID card) throws Exception {
		return call("POST", TransactionTests.TRANSACTIONS, RefundTests.refund(purchase, account, card, "1.00",
				LoginFlow.today()).replace(TransactionTests.MERCHANT, person.device()), person);
	}

	/** The merchant is the name of the device, which is a secret of the victim. */
	private HttpResponse<String> buy(Person person, UUID request, UUID account, UUID card) throws Exception {
		return call("POST", TransactionTests.TRANSACTIONS, TransactionTests
			.purchase(request, account, card, LoginFlow.today())
			.replace(TransactionTests.MERCHANT, person.device()), person);
	}

	private void assertUnknown(HttpResponse<String> ofTheVictim, String method, String path, String body,
			Person attacker) throws Exception {
		HttpResponse<String> ofNobody = call(method, at(path, UUID.randomUUID(), UUID.randomUUID()), body, attacker);

		assertThat(ofTheVictim.statusCode()).isEqualTo(404);
		assertThat(ofNobody.statusCode()).isEqualTo(404);
		// The answer does not reveal that the account exists.
		assertThat(withoutInstance(ofTheVictim)).isEqualTo(withoutInstance(ofNobody));
		ContractTests.assertResponseMatches(ofTheVictim.request().uri().getPath(), ofTheVictim);
	}

	/** The error repeats the path that was sent. */
	private static Map<String, Object> withoutInstance(HttpResponse<String> response) throws Exception {
		Map<String, Object> problem = JSONObjectUtils.parse(response.body());
		problem.remove("instance");
		return problem;
	}

	/** The one that these tests created: a demo also starts with its own. */
	private UUID accountOf(Person person) throws Exception {
		return jdbc.queryForObject("SELECT id FROM credit_accounts WHERE user_id = ? AND request_id = ?", UUID.class,
				person.phone().user(), person.request());
	}

	private UUID cardOf(Person person) throws Exception {
		return jdbc.queryForObject("SELECT id FROM cards WHERE account_id = ? AND ending = '111'", UUID.class,
				accountOf(person));
	}

	/** A deletion says its version in the address. */
	private String at(String path, UUID account, UUID card) {
		return path.replace("{accountId}", account.toString()).replace("{cardId}", String.valueOf(card)).replace("{period}", "1")
				+ (currentAttack.startsWith("DELETE") ? "?version=1" : "");
	}

	/**
	 * Sends the operation with the token of the attacker and everything of the victim: the id of the
	 * route, the permission, and the user and the session as parameters and as fields of the body.
	 */
	private HttpResponse<String> attack(String method, String path, String body, Person attacker, Person victim)
			throws Exception {
		UUID user = victim.phone().user();
		UUID session = victim.phone().session();
		UUID account = accountOf(victim);
		UUID card = cardOf(victim);
		UUID purchase = purchaseOf(victim);
		UUID notification = pendingOf(victim);
		String address = path.replace("{id}", session.toString())
			.replace("{ingestionId}", notification.toString())
			.replace("{transactionId}", purchase.toString())
			.replace("{accountId}", account.toString())
			.replace("{cardId}", card.toString())
			.replace("{period}", "1") + "?version=%3$d&userId=%1$s&user_id=%1$s&sessionId=%2$s&session_id=%2$s&accountId=%4$s&cardId=%5$s"
					.formatted(user, session, path.contains(PURCHASE) ? 2 : 1, account, card);
		String fields = body.isEmpty() ? ""
				: "{\"userId\":\"%s\",\"sessionId\":\"%s\",".formatted(user, session) + body.substring(1);
		attacked.add(method + " " + path);

		HttpResponse<String> response = app().with(LoginFlow.PERMISSION, victim.permission())
			.call(method, address, fields, attacker.phone().accessToken());

		// An error repeats the path that the attacker sent.
		String answer = response.body();
		for (var sent : Map.of("{id}", session, "{accountId}", account, "{cardId}", card, "{transactionId}", purchase,
				"{ingestionId}", notification)
			.entrySet()) {
			answer = path.contains(sent.getKey()) ? answer.replace(sent.getValue().toString(), "id") : answer;
		}
		assertThat(answer).doesNotContain(secretsOfTheVictim);
		return response;
	}

	/** The identifiers of every row, also of the tables of later modules. */
	private void rememberSecrets(Person victim, Map<String, List<String>> rows) throws Exception {
		secretsOfTheVictim.clear();
		secretsOfTheVictim.addAll(List.of(victim.device(), FakeGoogle.OTHER_EMAIL, OTHER_SUB, "Persona Ajena"));
		for (List<String> table : rows.values()) {
			for (String row : table) {
				secretsOfTheVictim.add((String) JSONObjectUtils.parse(row).getOrDefault("id", victim.device()));
			}
		}
		assertThat(secretsOfTheVictim).contains(victim.phone().user().toString(), victim.phone().session().toString());
	}

	// The two users.

	private Person person(boolean demo, String sub, String email, String name, String device) throws Exception {
		if (demo) {
			Phone phone = Phone.of(app().startDemo(device));
			return new Person(true, null, device, phone, FakeGoogle.random(), FakeGoogle.random(), FakeGoogle.random(),
					account(phone, device), null);
		}
		Consumer<JWTClaimsSet.Builder> person = LoginFlow.person(sub, email).andThen(claims -> claims.claim("name", name));
		app().signIn(person, device + " 2");
		Phone phone = app().signIn(person, device);
		String captureToken = app().captureToken(phone, person);
		String permission = app().permission(phone, person);
		app().requestReauthentication(phone);
		LoginFlow pending = app();
		return new Person(false, name, device, phone, pending.reauthenticationCode(phone, person), pending.verifier,
				permission, account(phone, device), captureToken);
	}

	/** Its name and the one of its card are the ones of the device, which is a secret of the victim. */
	private UUID account(Phone phone, String name) throws Exception {
		UUID request = UUID.randomUUID();
		String body = CreditAccountTests.banamex(request, LoginFlow.today())
			.replace("Inventada", name)
			.replace("\"PHYSICAL\"", "\"PHYSICAL\",\"alias\":\"" + name + "\"");
		assertThat(app().post(CreditAccountTests.PATH, body, phone.accessToken()).statusCode()).isEqualTo(201);
		return request;
	}

	/** Every table with a user_id, also the ones of later modules. */
	private Map<String, List<String>> rowsOf(Person person) throws Exception {
		UUID user = person.phone().user();
		Map<String, List<String>> rows = new TreeMap<>();
		for (String table : tablesWithUserId()) {
			rows.put(table, rows(table, "user_id = ?", user));
		}
		assertThat(rows).containsKeys("sessions", "security_events", "reauthentication_permissions", "ingestion_tokens", "credit_accounts",
				"cutoff_rules", "cards", "transactions", "transaction_changes", "statement_cutoffs", "ingestion_events");
		assertThat(List.of(rows.get("cards"), rows.get("transactions"), rows.get("transaction_changes"),
				rows.get("statement_cutoffs"))).as("also the ones of a demo")
			.doesNotContain(List.of());
		if (!person.demo()) {
			assertThat(rows).as("the victim has something to lose in every table")
				.allSatisfy((table, found) -> assertThat(found).as(table).isNotEmpty());
		}
		rows.put("users", rows("users", "id = ?", user));
		rows.put("refresh_tokens",
				rows("refresh_tokens", "session_id IN (SELECT id FROM sessions WHERE user_id = ?)", user));
		assertThat(List.of(rows.get("users"), rows.get("refresh_tokens"))).doesNotContain(List.of());
		return rows;
	}

	private List<String> tablesWithUserId() {
		return jdbc.queryForList("""
				SELECT table_name FROM information_schema.columns
				WHERE table_schema = 'public' AND column_name = 'user_id'""", String.class);
	}

	private List<String> rows(String table, String condition, UUID user) {
		return jdbc.queryForList("SELECT to_jsonb(t)::text FROM " + table + " t WHERE " + condition + " ORDER BY 1",
				String.class, user);
	}

	private static boolean needsAToken(Operation operation) {
		return operation.getSecurity() == null || !operation.getSecurity().isEmpty();
	}

	private HttpResponse<String> call(String method, String path, Person person) throws Exception {
		return call(method, path, "", person);
	}

	private HttpResponse<String> call(String method, String path, String body, Person person) throws Exception {
		return app().call(method, path, body, person.phone().accessToken());
	}

	private LoginFlow app() {
		return new LoginFlow(port, google);
	}

}
