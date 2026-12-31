package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.nimbusds.jose.util.JSONObjectUtils;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import io.github.ahernandez986.gastos.auth.adapter.FakeGoogle;
import io.github.ahernandez986.gastos.auth.application.PurgeExpiredData;
import io.github.ahernandez986.gastos.auth.application.SecurityEvents;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The demo over HTTP, with a real database. LimitTests covers its attempts, PurgeTests its deletion
 * and IsolationTests what it cannot reach.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({ BackendIntegrationTests.Database.class, FakeGoogle.Setup.class })
@ExtendWith(OutputCaptureExtension.class)
class DemoTests {

	/** With a fraction, because tokens hold whole seconds. */
	private static final Instant NOW = Instant.parse("2030-01-15T12:00:00.750Z");

	private static final Instant END = Instant.parse("2030-01-16T12:00:00Z");

	private static final String SESSIONS = "/api/v1/sessions";

	private static final String EVENTS = "/api/v1/security-events";

	private static final String ME = "/api/v1/me";

	private static final String ACCOUNTS = CreditAccountTests.PATH;

	private static final String TRANSACTIONS = TransactionTests.TRANSACTIONS;

	@MockitoSpyBean
	SecurityEvents events;

	@MockitoSpyBean
	TransactionStore transactions;

	/** It would delete the ended demos while these tests look at them. */
	@MockitoBean
	PurgeExpiredData purge;

	@LocalServerPort
	int port;

	@Autowired
	FakeGoogle google;

	@Autowired
	FakeGoogle.MovableClock clock;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	PostgreSQLContainer postgres;

	@BeforeEach
	void emptyTables() {
		jdbc.execute("TRUNCATE users, security_events, credit_accounts, transactions, ingestion_events CASCADE");
		clock.stopAt(NOW);
	}

	@AfterEach
	void resetClock() {
		clock.resume();
	}

	@Test
	void anyoneGetsATemporaryUserWithoutPersonalData() throws Exception {
		HttpResponse<String> response = app().startDemo("iPhone 15");

		assertThat(response.statusCode()).isEqualTo(200);
		ContractTests.assertResponseMatches(LoginFlow.DEMO, response);
		assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
		assertThat(response.headers().map()).doesNotContainKey("set-cookie");
		Phone demo = Phone.of(response);
		assertThat(demo.claims().getClaims()).containsEntry("demo", true).doesNotContainKey("pv");
		assertThat(jdbc.queryForMap("SELECT * FROM users")).containsEntry("id", demo.user())
			.containsEntry("is_demo", true)
			.containsEntry("name", null)
			.containsEntry("privacy_notice_version", null);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM user_identities", Integer.class)).isZero();
		assertThat(JSONObjectUtils.parse(call("GET", ME, demo).body()))
			.isEqualTo(Map.of("demo", true, "demoEndsAt", END.toString()));
		assertThat(call("GET", EVENTS, demo).body()).contains("SIGNED_IN", "iPhone 15");
	}

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{\"deviceName\":null}", "{\"deviceName\":\"\"}", "{\"deviceName\":\" x\"}", "{" })
	void anInvalidRequestCreatesNothing(String body) throws Exception {
		HttpResponse<String> response = app().post(LoginFlow.DEMO, body, null);

		assertThat(response.statusCode()).isEqualTo(400);
		ContractTests.assertResponseMatches(LoginFlow.DEMO, response);
		assertThat(users()).isZero();
	}

	@Test
	void ifTheTransactionFailsNothingIsCreated() throws Exception {
		doThrow(new IllegalStateException("invented private text")).when(events)
			.write(any(), any(), any(), any(), any());

		assertThat(app().startDemo("iPhone 15").statusCode()).isEqualTo(500);

		assertThat(users()).isZero();
	}

	// What it starts with. InventedDataTests checks it on every day of two years.

	@Test
	void theAppOpensWithAnAccountCloseToItsLimit() throws Exception {
		Phone demo = start();

		Map<String, Object> list = read(ACCOUNTS, demo);
		List<Map<String, Object>> accounts = objects(list, "accounts");

		assertThat(accounts).extracting(account -> account.get("bank")).containsExactly("BANAMEX", "BANORTE");
		Map<String, Object> first = accounts.getFirst();
		assertThat(object(list, "lastUsed")).containsEntry("accountId", first.get("id"));
		assertThat(first).containsEntry("spent", "6240.00").containsEntry("spendingLimit", "8000.00");
		Map<String, Object> summary = read(ACCOUNTS + "/" + first.get("id") + "/summary", demo);
		assertThat(object(summary, "limit")).containsEntry("percent", 78L).containsEntry("state", "UNDER");
		assertThat(object(summary, "installments")).containsEntry("spent", "749.00")
			.containsEntry("pending", "2996.00")
			.containsEntry("active", 1L);
		assertThat(objects(summary, "latest")).hasSize(3);
		assertThat(read(TRANSACTIONS + "?period=2&accountId=" + first.get("id"), demo).toString()).contains("REFUND");
		assertThat(objects(read(TRANSACTIONS + "?period=2&accountId=" + first.get("id"), demo), "earlierInstallments"))
			.as("the section of Movimientos").hasSize(1);
		for (Map<String, Object> account : accounts) {
			assertThat(objects(read(TRANSACTIONS + "?period=1&accountId=" + account.get("id"), demo), "transactions"))
				.as("the previous period").isNotEmpty();
		}

		assertThat(buy(demo, first).statusCode()).isEqualTo(201);

		assertThat(object(read(ACCOUNTS + "/" + first.get("id") + "/summary", demo), "limit"))
			.containsEntry("state", "NEAR");
	}

	/** Fails after the user, the session and the accounts are written. */
	@Test
	void ifTheDataFailsThereIsNoDemo(CapturedOutput output) throws Exception {
		doThrow(new IllegalStateException("invented private text")).when(transactions).addAll(any(), any());

		HttpResponse<String> response = app().startDemo("iPhone 15");

		assertThat(response.statusCode()).isEqualTo(500);
		assertThat(response.body()).doesNotContain("invented private text");
		assertThat(output.getAll()).doesNotContain("invented private text");
		for (String table : List.of("users", "sessions", "refresh_tokens", "security_events", "credit_accounts",
				"cutoff_rules", "cards", "transactions")) {
			assertThat(count(table)).as(table).isZero();
		}
	}

	@Test
	void eachDemoHasItsOwnData() throws Exception {
		Phone demo = start();
		Phone other = start();
		Map<String, Object> foreign = objects(read(ACCOUNTS, other), "accounts").getFirst();
		String before = read(ACCOUNTS, other).toString();
		String purchase = (String) objects(read(TRANSACTIONS + "?accountId=" + foreign.get("id"), other), "transactions")
			.getFirst()
			.get("id");

		for (String path : List.of(ACCOUNTS + "/" + foreign.get("id") + "/summary",
				TRANSACTIONS + "?accountId=" + foreign.get("id"), TRANSACTIONS + "/" + purchase)) {
			assertThat(call("GET", path, demo).statusCode()).as(path).isEqualTo(404);
		}
		assertThat(buy(demo, foreign).statusCode()).isEqualTo(404);
		assertThat(call("DELETE", TRANSACTIONS + "/" + purchase + "?version=1", demo).statusCode()).isEqualTo(404);

		assertThat(read(ACCOUNTS, demo).toString()).doesNotContain((String) foreign.get("id"));
		assertThat(read(ACCOUNTS, other)).hasToString(before);
	}

	/** In total and not by day, because a demo touches two of them. */
	@Test
	void aDemoKeepsAtMostTwoHundredTransactions() throws Exception {
		Phone demo = start();
		Map<String, Object> account = objects(read(ACCOUNTS, demo), "accounts").getFirst();
		String request = purchaseIn(account);
		assertThat(app().post(TRANSACTIONS, request, demo.accessToken()).statusCode()).isEqualTo(201);
		jdbc.update("""
				INSERT INTO transactions (id, user_id, request_id, account_id, card_id, amount, merchant, date, created_at)
				SELECT gen_random_uuid(), user_id, gen_random_uuid(), account_id, card_id, amount, merchant, date, created_at
				FROM transactions, generate_series(1, ?) WHERE merchant = ?""", 199 - count("transactions"),
				TransactionTests.MERCHANT);

		assertThat(CreditAccountApi.statuses(3, () -> buy(demo, account))).containsExactlyInAnyOrder(201, 409, 409);

		assertThat(count("transactions")).isEqualTo(200);
		assertThat(app().post(TRANSACTIONS, request, demo.accessToken()).statusCode()).as("a retry finds its purchase")
			.isEqualTo(200);
		// The next day in Mexico City, before the demo ends.
		clock.stopAt(END.minus(Duration.ofHours(1)));
		Phone later = renew(demo);
		HttpResponse<String> rejected = buy(later, account);
		assertThat(rejected.statusCode()).isEqualTo(409);
		assertThat(JSONObjectUtils.parse(rejected.body())).containsEntry("type", "/problems/demo-limit-reached");
		ContractTests.assertResponseMatches(TRANSACTIONS, rejected);
		String last = (String) objects(read(TRANSACTIONS + "?accountId=" + account.get("id"), later), "transactions")
			.getFirst()
			.get("id");
		assertThat(call("DELETE", TRANSACTIONS + "/" + last + "?version=1", later).statusCode()).isEqualTo(204);
		assertThat(buy(later, account).statusCode()).as("the place of the deleted one").isEqualTo(201);
	}

	private HttpResponse<String> buy(Phone phone, Map<String, Object> account) throws Exception {
		return app().post(TRANSACTIONS, purchaseIn(account), phone.accessToken());
	}

	private static String purchaseIn(Map<String, Object> account) {
		return TransactionTests
			.purchase(UUID.randomUUID(), account.get("id"), (String) objects(account, "cards").getFirst().get("id"),
					"2030-01-15")
			.replace("142.00", "200.00");
	}

	private Map<String, Object> read(String path, Phone phone) throws Exception {
		HttpResponse<String> response = call("GET", path, phone);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		ContractTests.assertResponseMatches(response.request().uri().getPath(), response);
		return JSONObjectUtils.parse(response.body());
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> object(Map<String, Object> parent, String field) {
		return (Map<String, Object>) parent.get(field);
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> objects(Map<String, Object> parent, String field) {
		return (List<Map<String, Object>>) parent.get(field);
	}

	// The end.

	@Test
	void theDemoEndsExactlyAfterADayAndRefreshingDoesNotExtendIt() throws Exception {
		Phone demo = start();
		clock.stopAt(END.minus(Duration.ofHours(1)));
		demo = renew(demo);
		assertThat(demo.claims().getExpirationTime())
			.isEqualTo(Date.from(END.minus(Duration.ofHours(1)).plus(Duration.ofMinutes(15))));

		clock.stopAt(END.minus(Duration.ofMinutes(5)));
		HttpResponse<String> last = refresh(demo);
		ContractTests.assertResponseMatches(LoginFlow.REFRESH, last);
		assertThat(JSONObjectUtils.parse(last.body())).containsEntry("expiresIn", 300L);
		demo = Phone.of(last);
		assertThat(demo.claims().getExpirationTime()).isEqualTo(Date.from(END));
		assertThat(jdbc.queryForObject("SELECT expires_at = ? FROM sessions", Boolean.class,
				END.atOffset(ZoneOffset.UTC)))
			.isTrue();

		clock.stopAt(END.minusMillis(1));
		demo = renew(demo);
		assertThat(call("GET", ME, demo).statusCode()).isEqualTo(200);

		clock.stopAt(END);
		for (String path : List.of(ME, SESSIONS, EVENTS)) {
			assertThat(call("GET", path, demo).statusCode()).as(path).isEqualTo(401);
		}
		assertThat(refresh(demo).statusCode()).isEqualTo(401);
		assertThat(users()).as("the row is still there").isEqualTo(1);
	}

	@Test
	void aReusedTokenClosesTheDemo() throws Exception {
		Phone stolen = start();
		Phone renewed = renew(stolen);

		assertThat(refresh(stolen).statusCode()).isEqualTo(401);

		assertThat(refresh(renewed).statusCode()).isEqualTo(401);
		assertThat(call("GET", ME, renewed).statusCode()).isEqualTo(401);
	}

	/** Only the mark of the demo avoids the list of authorized emails. */
	@Test
	void aUserWithoutAnEmailIsNotADemo() throws Exception {
		Phone person = signIn();
		jdbc.update("DELETE FROM user_identities");

		assertThat(refresh(person).statusCode()).isEqualTo(401);
	}

	// The fifty places.

	@Test
	void simultaneousStartsDoNotPassTheMaximum() throws Exception {
		insertDemos(48, END);
		insertDemos(1, NOW.plusSeconds(90));
		insertDemos(3, NOW);
		signIn();

		List<HttpResponse<String>> responses = together(Collections.nCopies(4, () -> app().startDemo("iPhone 15")));

		assertThat(responses).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(200, 503, 503, 503);
		for (HttpResponse<String> response : responses) {
			if (response.statusCode() == 503) {
				ContractTests.assertResponseMatches(LoginFlow.DEMO, response);
				assertThat(response.headers().allValues("Retry-After")).containsExactly("90");
			}
		}
		assertThat(users()).isEqualTo(49 + 3 + 1 + 1);

		// The wait that it announced is enough.
		clock.stopAt(NOW.plusSeconds(90));
		assertThat(app().startDemo("iPhone 15").statusCode()).isEqualTo(200);
	}

	/** Owner decision: otherwise leaving and coming back would avoid the maximum. */
	@Test
	void aDemoThatSignedOutKeepsItsPlace() throws Exception {
		insertDemos(49, END);
		assertThat(call("POST", "/api/v1/auth/logout", start()).statusCode()).isEqualTo(204);

		assertThat(app().startDemo("iPhone 15").statusCode()).isEqualTo(503);
	}

	@Test
	void noTokenReachesTheLogs(CapturedOutput output) throws Exception {
		Phone demo = start();
		Phone renewed = renew(demo);

		assertThat(output.getAll()).doesNotContain(demo.accessToken(), demo.refreshToken(), renewed.accessToken(),
				renewed.refreshToken());
	}

	private LoginFlow app() {
		return new LoginFlow(port, google);
	}

	private Phone start() throws Exception {
		return Phone.of(app().startDemo("iPhone 15"));
	}

	private Phone signIn() throws Exception {
		return app().signIn(LoginFlow.person("100000000000000000001", FakeGoogle.EMAIL), "iPhone 15");
	}

	private HttpResponse<String> refresh(Phone phone) throws Exception {
		return app().post(LoginFlow.REFRESH, LoginFlow.refreshBody(phone.refreshToken()), null);
	}

	private Phone renew(Phone phone) throws Exception {
		return Phone.of(refresh(phone));
	}

	private HttpResponse<String> call(String method, String path, Phone phone) throws Exception {
		return app().call(method, path, "", phone.accessToken());
	}

	private int users() {
		return count("users");
	}

	private int count(String table) {
		return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
	}

	private void insertDemos(int count, Instant endsAt) {
		for (int i = 0; i < count; i++) {
			jdbc.update("INSERT INTO users (id, is_demo, expires_at, created_at) VALUES (?, TRUE, ?, ?)",
					UUID.randomUUID(), endsAt.atOffset(ZoneOffset.UTC), NOW.atOffset(ZoneOffset.UTC));
		}
	}

	/** Holds the lock of the starts until every one waits for it, so that they really coincide. */
	private <T> List<T> together(List<Callable<T>> actions) throws Exception {
		try (Connection holder = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(),
				postgres.getPassword()); var threads = Executors.newFixedThreadPool(actions.size())) {
			holder.setAutoCommit(false);
			List<Future<T>> futures;
			try (Statement statement = holder.createStatement()) {
				statement.execute("SELECT pg_advisory_xact_lock(7213050024)");
				futures = actions.stream().map(threads::submit).toList();
				Instant limit = Instant.now().plusSeconds(20);
				int waiting = 0;
				while (waiting < actions.size()) {
					assertThat(Instant.now()).as("every start waits").isBefore(limit);
					Thread.sleep(10);
					try (ResultSet row = statement.executeQuery("SELECT count(*) FROM pg_locks WHERE NOT granted")) {
						row.next();
						waiting = row.getInt(1);
					}
				}
			}
			finally {
				holder.rollback();
			}
			List<T> results = new ArrayList<>();
			for (Future<T> future : futures) {
				results.add(future.get());
			}
			return results;
		}
	}

}
