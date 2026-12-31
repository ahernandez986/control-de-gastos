package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

import com.nimbusds.jose.util.JSONObjectUtils;
import com.nimbusds.jwt.JWTClaimsSet;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import io.github.ahernandez986.gastos.auth.CurrentSessions;
import io.github.ahernandez986.gastos.auth.adapter.FakeGoogle;
import io.github.ahernandez986.gastos.auth.application.PurgeExpiredData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** What the tests of the credit accounts and their purchases share. All of them use the same application. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({ BackendIntegrationTests.Database.class, FakeGoogle.Setup.class })
@ExtendWith(OutputCaptureExtension.class)
abstract class CreditAccountApi {

	static final String PATH = "/api/v1/credit-accounts";

	static final String PREVIEW = PATH + "/preview";

	static final Consumer<JWTClaimsSet.Builder> PERSON = LoginFlow.person("100000000000000000001",
			FakeGoogle.EMAIL);

	/** 23 December in Mexico City. The cutoff of day 10 was the 10th, and the next one moves to Friday 8 January. */
	static final Instant NOW = Instant.parse("2026-12-23T18:00:00Z");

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
	TransactionTemplate transaction;

	@Autowired
	ApplicationEventPublisher events;

	@Autowired
	CurrentSessions currentSessions;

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

	static String banamex() {
		return CreditAccountTests.banamex(UUID.randomUUID(), "2026-12-11");
	}

	static String banorte() {
		return """
				{"requestId":"%s","bank":"BANORTE","alias":"Oro","notificationEnding":"4444","cutoffDay":10,
				 "paymentDays":20,"spendingLimit":"15000.00","startsOn":"2026-12-23","cards":[]}"""
			.formatted(UUID.randomUUID());
	}

	/** Holds the user until both requests wait for them, the first one before the second. */
	List<Integer> inOrder(Phone phone, Callable<HttpResponse<String>> first,
			Callable<HttpResponse<String>> second) throws Exception {
		try (ExecutorService threads = Executors.newFixedThreadPool(2);
				Connection holder = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(),
						postgres.getPassword());
				Statement statement = holder.createStatement()) {
			holder.setAutoCommit(false);
			statement.execute("SELECT FROM users FOR UPDATE");
			Future<HttpResponse<String>> one = threads.submit(first);
			awaitWaiting(1);
			Future<HttpResponse<String>> two = threads.submit(second);
			awaitWaiting(2);
			holder.rollback();
			return List.of(one.get().statusCode(), two.get().statusCode());
		}
	}

	void awaitWaiting(int requests) {
		await().atMost(Duration.ofSeconds(10))
			.until(() -> count("pg_stat_activity WHERE datname = current_database() AND wait_event_type = 'Lock'") == requests);
	}

	static List<Integer> statuses(int times, Callable<HttpResponse<String>> request) throws Exception {
		try (ExecutorService threads = Executors.newFixedThreadPool(times)) {
			List<Integer> statuses = new ArrayList<>();
			for (var answer : threads.invokeAll(Collections.nCopies(times, request))) {
				statuses.add(answer.get().statusCode());
			}
			return statuses;
		}
	}

	void assertNothingLeft() {
		awaitNoPendingEvents();
		for (String table : List.of("users", "credit_accounts", "cutoff_rules", "cards", "transactions",
				"transaction_changes", "statement_cutoffs", "ingestion_events")) {
			assertThat(count(table)).as(table).isZero();
		}
	}

	void awaitNoPendingEvents() {
		await().atMost(Duration.ofSeconds(20)).until(() -> count("event_publication") == 0);
	}

	static void assertProblem(HttpResponse<String> response, int status, String type) throws Exception {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
		assertThat(JSONObjectUtils.parse(response.body()).get("type")).isEqualTo(type);
		ContractTests.assertResponseMatches(response.request().uri().getPath(), response);
	}

	int count(String table) {
		return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
	}

	static String twoCards() {
		return banamex().replace("}]", "},{\"ending\":\"222\",\"type\":\"VIRTUAL\",\"alias\":\"En línea\"}]");
	}

	Map<String, Object> created(Phone phone, String body) throws Exception {
		HttpResponse<String> response = create(phone, body);
		assertThat(response.statusCode()).isEqualTo(201);
		return JSONObjectUtils.parse(response.body());
	}

	static Map<String, Object> ok(HttpResponse<String> response) throws Exception {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		ContractTests.assertResponseMatches(response.request().uri().getPath(), response);
		return JSONObjectUtils.parse(response.body());
	}

	HttpResponse<String> put(Phone phone, String path, String body) throws Exception {
		return app().call("PUT", path, body, phone.accessToken());
	}

	HttpResponse<String> delete(Phone phone, String path, int version) throws Exception {
		return app().call("DELETE", path + "?version=" + version, "", phone.accessToken());
	}

	static String path(Map<String, Object> account) {
		return CreditAccountTests.PATH + "/" + account.get("id");
	}

	static String card(Map<String, Object> account, String cardId) {
		return path(account) + "/cards/" + cardId;
	}

	static String cardId(Map<String, Object> account, int index) {
		return (String) cards(account).get(index).get("id");
	}

	@SuppressWarnings("unchecked")
	static List<Map<String, Object>> cards(Map<String, Object> account) {
		return (List<Map<String, Object>>) account.get("cards");
	}

	/** A purchase of 142 pesos today. Without a card if it is null. */
	static String purchase(Map<String, Object> account, String cardId) {
		return TransactionTests.purchase(UUID.randomUUID(), account.get("id"), cardId, "2026-12-23");
	}

	Map<String, Object> bought(Phone phone, Map<String, Object> account, String cardId) throws Exception {
		HttpResponse<String> response = post(phone, TransactionTests.TRANSACTIONS, purchase(account, cardId));
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return JSONObjectUtils.parse(response.body());
	}

	Map<String, Object> buy(Phone phone, Map<String, Object> account, int card, String amount, String date,
			String category) throws Exception {
		String body = TransactionTests.purchase(UUID.randomUUID(), account.get("id"), cardId(account, card), date)
			.replace("142.00", amount);
		HttpResponse<String> response = post(phone, TransactionTests.TRANSACTIONS,
				category == null ? body : body.replace("}", ",\"category\":\"" + category + "\"}"));
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return JSONObjectUtils.parse(response.body());
	}

	Map<String, Object> listed(Phone phone, Map<String, Object> account, String filters) throws Exception {
		return ok(get(phone, query(account, filters)));
	}

	HttpResponse<String> get(Phone phone, String path) throws Exception {
		return app().call("GET", path, "", phone.accessToken());
	}

	static String query(Map<String, Object> account, String filters) {
		return TransactionTests.TRANSACTIONS + "?accountId=" + account.get("id") + filters;
	}

	static String purchasePath(Object id) {
		return TransactionTests.TRANSACTIONS + "/" + id;
	}

	static String id(Map<String, Object> purchase) {
		return (String) purchase.get("id");
	}

	@SuppressWarnings("unchecked")
	static List<Map<String, Object>> transactions(Map<String, Object> list) {
		return (List<Map<String, Object>>) list.get("transactions");
	}

	@SuppressWarnings("unchecked")
	static Map<String, Object> transaction(Map<String, Object> detail) {
		return (Map<String, Object>) detail.get("transaction");
	}

	@SuppressWarnings("unchecked")
	static List<Map<String, Object>> history(Map<String, Object> detail) {
		return (List<Map<String, Object>>) detail.get("changes");
	}

	@SuppressWarnings("unchecked")
	static Map<String, Object> period(Map<String, Object> account) {
		return (Map<String, Object>) account.get("currentPeriod");
	}

	@SuppressWarnings("unchecked")
	static List<Map<String, Object>> accounts(HttpResponse<String> response) throws Exception {
		assertThat(response.statusCode()).isEqualTo(200);
		return (List<Map<String, Object>>) JSONObjectUtils.parse(response.body()).get("accounts");
	}

	static UUID userOf(Phone phone) {
		try {
			return phone.user();
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

	String permission(Phone phone) throws Exception {
		return app().permission(phone, PERSON);
	}

	Phone signIn() throws Exception {
		return app().signIn(PERSON, "iPhone 15");
	}

	HttpResponse<String> create(Phone phone, String body) throws Exception {
		return post(phone, PATH, body);
	}

	HttpResponse<String> post(Phone phone, String path, String body) throws Exception {
		return app().post(path, body, phone.accessToken());
	}

	HttpResponse<String> list(Phone phone) throws Exception {
		return app().call("GET", PATH, "", phone.accessToken());
	}

	LoginFlow app() {
		return new LoginFlow(port, google);
	}

}
