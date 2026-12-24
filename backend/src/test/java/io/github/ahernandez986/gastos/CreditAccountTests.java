package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import io.github.ahernandez986.gastos.auth.UserDeletedEvent;
import io.github.ahernandez986.gastos.auth.adapter.FakeGoogle;
import io.github.ahernandez986.gastos.auth.application.PurgeExpiredData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Credit accounts over HTTP, with a real database. PeriodScheduleTests covers the dates. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({ BackendIntegrationTests.Database.class, FakeGoogle.Setup.class })
@ExtendWith(OutputCaptureExtension.class)
class CreditAccountTests {

	static final String PATH = "/api/v1/credit-accounts";

	static final String PREVIEW = PATH + "/preview";

	private static final Consumer<JWTClaimsSet.Builder> PERSON = LoginFlow.person("100000000000000000001",
			FakeGoogle.EMAIL);

	/** 23 December in Mexico City. The cutoff of day 10 was the 10th, and the next one moves to Friday 8 January. */
	private static final Instant NOW = Instant.parse("2026-12-23T18:00:00Z");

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
		jdbc.execute("TRUNCATE users, security_events, credit_accounts CASCADE");
		clock.stopAt(NOW);
	}

	@AfterEach
	void resetClock() {
		clock.resume();
	}

	/** A valid account, with only what the contract requires. */
	static String banamex(UUID requestId, String startsOn) {
		return """
				{"requestId":"%s","bank":"BANAMEX","alias":"Inventada","cutoffDay":10,"paymentDays":20,
				 "startsOn":"%s","cards":[{"ending":"111","type":"PHYSICAL"}]}""".formatted(requestId, startsOn);
	}

	private static String banamex() {
		return banamex(UUID.randomUUID(), "2026-12-11");
	}

	private static String banorte() {
		return """
				{"requestId":"%s","bank":"BANORTE","alias":"Oro","notificationEnding":"4444","cutoffDay":10,
				 "paymentDays":20,"spendingLimit":"15000.00","startsOn":"2026-12-23","cards":[]}"""
			.formatted(UUID.randomUUID());
	}

	@Test
	void anAccountOfBanamexIsCreatedAndListed() throws Exception {
		Phone phone = signIn();
		String body = banamex().replace("}]", "},{\"ending\":\"222\",\"type\":\"VIRTUAL\",\"alias\":\" En línea \"}]");

		HttpResponse<String> created = create(phone, body);

		assertThat(created.statusCode()).isEqualTo(201);
		ContractTests.assertResponseMatches(PATH, created);
		Map<String, Object> account = JSONObjectUtils.parse(created.body());
		assertThat(account).containsEntry("bank", "BANAMEX")
			.containsEntry("alias", "Inventada")
			.containsEntry("startsOn", "2026-12-11")
			.doesNotContainKeys("spendingLimit", "notificationEnding", "requestId");
		assertThat(period(account)).containsEntry("number", 1L)
			.containsEntry("start", "2026-12-11")
			.containsEntry("cutoff", "2027-01-08")
			.containsEntry("paymentDue", "2027-02-02")
			.containsEntry("confirmed", false)
			.containsEntry("partial", false)
			.containsEntry("calendarKnown", true);
		assertThat(created.body()).contains("\"alias\":\"En línea\"", "\"type\":\"VIRTUAL\"");
		HttpResponse<String> listed = list(phone);
		ContractTests.assertResponseMatches(PATH, listed);
		assertThat(listed.body()).isEqualTo("{\"accounts\":[" + created.body() + "]}");
	}

	/** Its cutoff moves forward and the payment counts from it. */
	@Test
	void anAccountOfBanorteDoesNotNeedCards() throws Exception {
		Phone phone = signIn();

		HttpResponse<String> created = create(phone, banorte());

		assertThat(created.statusCode()).isEqualTo(201);
		Map<String, Object> account = JSONObjectUtils.parse(created.body());
		assertThat(account).containsEntry("notificationEnding", "4444").containsEntry("spendingLimit", "15000.00");
		assertThat(period(account)).containsEntry("start", "2026-12-23")
			.containsEntry("cutoff", "2027-01-11")
			.containsEntry("paymentDue", "2027-02-02")
			.containsEntry("partial", true);
	}

	@Test
	void theListIsEmptyAtFirstAndFollowsTheDate() throws Exception {
		Phone phone = signIn();
		assertThat(list(phone).body()).isEqualTo("{\"accounts\":[]}");
		create(phone, banamex());
		clock.stopAt(NOW.plusSeconds(1));
		create(phone, banorte());
		// Still 8 January in Mexico City.
		clock.stopAt(Instant.parse("2027-01-09T05:59:59Z"));
		phone = signIn();
		assertThat(accounts(list(phone))).extracting(account -> account.get("alias")).containsExactly("Inventada", "Oro");
		assertThat(period(accounts(list(phone)).getFirst())).containsEntry("number", 1L);

		clock.stopAt(Instant.parse("2027-01-09T06:00:00Z"));

		assertThat(period(accounts(list(phone)).getFirst())).containsEntry("number", 2L)
			.containsEntry("start", "2027-01-09")
			.containsEntry("partial", false);
	}

	@Test
	void thePreviewSaysWhenTheAccountCanStartAndStoresNothing() throws Exception {
		HttpResponse<String> preview = post(signIn(), PREVIEW, "{\"bank\":\"BANAMEX\",\"cutoffDay\":10,\"paymentDays\":20}");

		assertThat(preview.statusCode()).isEqualTo(200);
		ContractTests.assertResponseMatches(PREVIEW, preview);
		assertThat(JSONObjectUtils.parse(preview.body())).isEqualTo(Map.of("today", "2026-12-23", "earliestStart",
				"2026-12-11", "cutoff", "2027-01-08", "paymentDue", "2027-02-02", "calendarKnown", true));
		assertThat(count("credit_accounts")).isZero();
	}

	@ParameterizedTest
	@CsvSource({ "2026-12-10, 409", "2026-12-11, 201", "2026-12-23, 201", "2026-12-24, 409" })
	void theAccountStartsInTheCurrentPeriod(String startsOn, int status) throws Exception {
		HttpResponse<String> response = create(signIn(), banamex(UUID.randomUUID(), startsOn));

		assertThat(response.statusCode()).isEqualTo(status);
		if (status == 409) {
			assertProblem(response, 409, "/problems/start-date-out-of-range");
		}
	}

	@Test
	void sendingTheSameFormTwiceCreatesOneAccount() throws Exception {
		Phone phone = signIn();
		String body = banamex().replace("}]", "},{\"ending\":\"222\",\"type\":\"VIRTUAL\"}]");
		HttpResponse<String> first = create(phone, body);
		// Also when that start would no longer be valid.
		clock.stopAt(NOW.plus(Duration.ofDays(40)));
		phone = signIn();

		HttpResponse<String> second = create(phone, body);

		assertThat(second.statusCode()).isEqualTo(200);
		ContractTests.assertResponseMatches(PATH, second);
		assertThat(JSONObjectUtils.parse(second.body()).get("id")).isEqualTo(JSONObjectUtils.parse(first.body()).get("id"));
		assertProblem(create(phone, body.replace("Inventada", "Otra")), 409, "/problems/account-already-created");
		assertThat(count("credit_accounts")).isEqualTo(1);
		assertThat(count("cards")).isEqualTo(2);
	}

	@Test
	void theSameRequestIdOfAnotherPersonIsAnotherAccount() throws Exception {
		String body = banamex();
		assertThat(create(signIn(), body).statusCode()).isEqualTo(201);
		Phone other = app().signIn(LoginFlow.person("100000000000000000002", FakeGoogle.OTHER_EMAIL), "Ajeno");

		assertThat(create(other, body).statusCode()).isEqualTo(201);
	}

	@Test
	void simultaneousRequestsCreateOneAccountAndNeverPassTheMaximum() throws Exception {
		Phone phone = signIn();
		String same = banamex();
		assertThat(statuses(4, () -> create(phone, same))).containsExactlyInAnyOrder(201, 200, 200, 200);
		for (int i = 0; i < 7; i++) {
			assertThat(create(phone, banamex()).statusCode()).isEqualTo(201);
		}

		assertThat(statuses(4, () -> create(phone, banamex()))).containsExactlyInAnyOrder(201, 201, 409, 409);

		assertThat(count("credit_accounts")).isEqualTo(10);
		assertProblem(create(phone, banamex()), 409, "/problems/account-limit-reached");
		// A retry still finds its account.
		assertThat(create(phone, same).statusCode()).isEqualTo(200);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			"Inventada"          | "5555 6666 7777 8884"
			"Inventada"          | "Oro 05/28"
			"PHYSICAL"           | "PHYSICAL","alias":"5555666677778884"
			""")
	void aCardNumberInANameIsNeverRepeated(String original, String replacement, CapturedOutput output) throws Exception {
		HttpResponse<String> response = create(signIn(), banamex().replace(original, replacement));

		assertProblem(response, 400, "/problems/alias-not-allowed");
		assertThat(response.body() + output).doesNotContain("7777", "05/28");
		assertThat(count("credit_accounts")).isZero();
	}

	/** Some do not even have the type that Java expects, and that error quotes the value. */
	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			"111"                | "98765"
			"111"                | null
			"cutoffDay":10       | "cutoffDay":32
			"cutoffDay":10       | "cutoffDay":"98765x"
			"cutoffDay":10,      | ''
			"paymentDays":20     | "paymentDays":61
			"BANAMEX"            | "98765"
			"BANAMEX"            | 0
			"PHYSICAL"           | 0
			"cutoffDay":10       | "cutoffDay":10.9
			"cutoffDay":10       | "cutoffDay":"10"
			"PHYSICAL"           | "98765"
			"2026-12-11"         | "98765"
			"2026-12-11"         | null
			"requestId":"        | "requestId":"98765
			"requestId"          | "other"
			"Inventada"          | null
			"Inventada"          | {"a":"98765"}
			[{"ending":"111","type":"PHYSICAL"}] | [null]
			[{"ending":"111","type":"PHYSICAL"}] | null
			[{"ending":"111","type":"PHYSICAL"}] | []
			"alias"              | "spendingLimit":"98765","alias"
			"alias"              | "spendingLimit":"1e9","alias"
			"alias"              | "spendingLimit":"0.00","alias"
			"alias"              | "spendingLimit":"01.00","alias"
			"alias"              | "notificationEnding":"9876","alias"
			""")
	void invalidDataIsRejectedWithoutRepeatingIt(String original, String replacement, CapturedOutput output)
			throws Exception {
		String body = banamex();
		String broken = body.replace(original, replacement);
		assertThat(broken).isNotEqualTo(body);

		HttpResponse<String> response = create(signIn(), broken);

		assertProblem(response, 400, null);
		assertThat(response.body() + output).doesNotContain("9876");
		assertThat(count("credit_accounts")).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{\"bank\":\"BANAMEX\",\"cutoffDay\":0,\"paymentDays\":20}",
			"{\"bank\":\"BANAMEX\",\"cutoffDay\":10}", "{\"cutoffDay\":10,\"paymentDays\":20}", "null", "" })
	void invalidTermsHaveNoPreview(String body) throws Exception {
		assertProblem(post(signIn(), PREVIEW, body), 400, null);
	}

	/** After a restart the list in memory is empty, so only the database knows (RA-02). */
	@Test
	void theTokenOfAClosedSessionReachesNothing() throws Exception {
		Phone phone = signIn();
		create(phone, banamex());
		jdbc.update("UPDATE sessions SET revoked_at = started_at, revocation_reason = 'SIGNED_OUT'");

		assertThat(create(phone, banamex()).statusCode()).isEqualTo(401);
		assertThat(count("credit_accounts")).isEqualTo(1);
		phone = signIn();
		assertThat(list(phone).statusCode()).isEqualTo(200);
		jdbc.update("UPDATE sessions SET revoked_at = started_at, revocation_reason = 'SIGNED_OUT'");
		assertThat(list(phone).statusCode()).isEqualTo(401);
	}

	// The deletion of the user (docs/adr/0011).

	@Test
	void deletingTheUserDeletesTheirAccountsAndNoOther() throws Exception {
		Phone phone = signIn();
		create(phone, banamex());
		Phone other = app().signIn(LoginFlow.person("100000000000000000002", FakeGoogle.OTHER_EMAIL), "Ajeno");
		create(other, banamex());

		assertThat(app().deleteAccount(phone, permission(phone)).statusCode()).isEqualTo(204);

		awaitNoPendingEvents();
		for (String table : List.of("credit_accounts", "cutoff_rules", "cards")) {
			assertThat(jdbc.queryForList("SELECT user_id FROM " + table, UUID.class)).as(table)
				.containsExactly(other.user());
		}
		// The event can arrive twice.
		transaction.executeWithoutResult(status -> events.publishEvent(new UserDeletedEvent(userOf(phone))));
		awaitNoPendingEvents();
		assertThat(count("credit_accounts")).isEqualTo(1);
	}

	/** The creation holds the user, so the deletion waits and then finds what was created. */
	@Test
	void aDeletionThatArrivesDuringACreationDeletesItToo() throws Exception {
		Phone phone = signIn();
		String permission = permission(phone);

		List<Integer> statuses = inOrder(phone, () -> create(phone, banamex()),
				() -> app().deleteAccount(phone, permission));

		assertThat(statuses).containsExactly(201, 204);
		assertNothingLeft();
	}

	@Test
	void aCreationThatArrivesDuringADeletionCreatesNothing() throws Exception {
		Phone phone = signIn();
		String permission = permission(phone);

		List<Integer> statuses = inOrder(phone, () -> app().deleteAccount(phone, permission),
				() -> create(phone, banamex()));

		assertThat(statuses).containsExactly(204, 401);
		assertNothingLeft();
	}

	/** The list has read the rules when the account of another device arrives. */
	@Test
	void theListDoesNotFailWhileAnAccountIsCreated() throws Exception {
		Phone phone = signIn();
		create(phone, banamex());
		try (ExecutorService threads = Executors.newFixedThreadPool(1);
				Connection other = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(),
						postgres.getPassword());
				Statement statement = other.createStatement()) {
			other.setAutoCommit(false);
			statement.execute("LOCK TABLE cards IN ACCESS EXCLUSIVE MODE");
			Future<HttpResponse<String>> list = threads.submit(() -> app().call("GET", PATH, "", phone.accessToken()));
			awaitWaiting(1);
			statement.execute("""
					INSERT INTO credit_accounts SELECT gen_random_uuid(), user_id, gen_random_uuid(), bank, alias,
					notification_ending, spending_limit, starts_on, created_at FROM credit_accounts""");
			other.commit();

			assertThat(list.get().statusCode()).isEqualTo(200);
			assertThat((List<?>) JSONObjectUtils.parse(list.get().body()).get("accounts")).hasSize(1);
		}
	}

	/** Outside a transaction the lock would end at once. */
	@Test
	void theUserIsOnlyLockedInsideATransaction() throws Exception {
		Phone phone = signIn();
		UUID user = phone.user();
		UUID session = phone.session();

		assertThatThrownBy(() -> currentSessions.requireOpenAndLockUser(user, session))
			.isInstanceOf(IllegalTransactionStateException.class);
	}

	// The database rejects what a mistake in the code would let through.

	@ParameterizedTest
	@ValueSource(strings = { "UPDATE cards SET user_id = gen_random_uuid()",
			"UPDATE cutoff_rules SET user_id = gen_random_uuid()", "UPDATE cards SET ending = '12345'",
			"UPDATE cards SET type = 'OTHER'", "UPDATE cards SET alias = repeat('x', 31)",
			"UPDATE credit_accounts SET bank = 'OTHER'", "UPDATE credit_accounts SET notification_ending = '4444'",
			"UPDATE credit_accounts SET bank = 'BANORTE'",
			"UPDATE credit_accounts SET bank = 'BANORTE', notification_ending = '444'",
			"UPDATE credit_accounts SET alias = ''", "UPDATE credit_accounts SET spending_limit = 0",
			"UPDATE cutoff_rules SET cutoff_day = 32", "UPDATE cutoff_rules SET payment_days = 61",
			"UPDATE cutoff_rules SET from_period = 0", "UPDATE cutoff_rules SET first_month = '2026-12-02'",
			"UPDATE cutoff_rules SET cutoff_type = 'OTHER'",
			"INSERT INTO cards SELECT gen_random_uuid(), user_id, account_id, ending, type, alias, created_at FROM cards",
			"""
					INSERT INTO cutoff_rules SELECT gen_random_uuid(), user_id, account_id, from_period, first_month, cutoff_day,
					cutoff_type, payment_days FROM cutoff_rules""",
			"""
					INSERT INTO credit_accounts SELECT gen_random_uuid(), user_id, request_id, bank, alias, notification_ending,
					spending_limit, starts_on, created_at FROM credit_accounts""" })
	void theDatabaseRejectsInvalidRows(String sql) throws Exception {
		assertThat(create(signIn(), banamex()).statusCode()).isEqualTo(201);

		assertThatThrownBy(() -> jdbc.update(sql)).isInstanceOf(DataIntegrityViolationException.class);
	}

	// Helpers.

	/** Holds the user until both requests wait for them, the first one before the second. */
	private List<Integer> inOrder(Phone phone, Callable<HttpResponse<String>> first,
			Callable<HttpResponse<String>> second) throws Exception {
		try (ExecutorService threads = Executors.newFixedThreadPool(2);
				Connection holder = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(),
						postgres.getPassword());
				Statement statement = holder.createStatement()) {
			holder.setAutoCommit(false);
			statement.execute("SELECT FROM users WHERE id = '" + phone.user() + "' FOR UPDATE");
			Future<HttpResponse<String>> one = threads.submit(first);
			awaitWaiting(1);
			Future<HttpResponse<String>> two = threads.submit(second);
			awaitWaiting(2);
			holder.rollback();
			return List.of(one.get().statusCode(), two.get().statusCode());
		}
	}

	private void awaitWaiting(int requests) {
		await().atMost(Duration.ofSeconds(10))
			.until(() -> count("pg_stat_activity WHERE datname = current_database() AND wait_event_type = 'Lock'") == requests);
	}

	private static List<Integer> statuses(int times, Callable<HttpResponse<String>> request) throws Exception {
		try (ExecutorService threads = Executors.newFixedThreadPool(times)) {
			List<Integer> statuses = new ArrayList<>();
			for (var answer : threads.invokeAll(Collections.nCopies(times, request))) {
				statuses.add(answer.get().statusCode());
			}
			return statuses;
		}
	}

	private void assertNothingLeft() {
		awaitNoPendingEvents();
		for (String table : List.of("users", "credit_accounts", "cutoff_rules", "cards")) {
			assertThat(count(table)).as(table).isZero();
		}
	}

	private void awaitNoPendingEvents() {
		await().atMost(Duration.ofSeconds(20)).until(() -> count("event_publication") == 0);
	}

	private static void assertProblem(HttpResponse<String> response, int status, String type) throws Exception {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
		assertThat(JSONObjectUtils.parse(response.body()).get("type")).isEqualTo(type);
		ContractTests.assertResponseMatches(response.request().uri().getPath(), response);
	}

	private int count(String table) {
		return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> period(Map<String, Object> account) {
		return (Map<String, Object>) account.get("currentPeriod");
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> accounts(HttpResponse<String> response) throws Exception {
		assertThat(response.statusCode()).isEqualTo(200);
		return (List<Map<String, Object>>) JSONObjectUtils.parse(response.body()).get("accounts");
	}

	private static UUID userOf(Phone phone) {
		try {
			return phone.user();
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

	private String permission(Phone phone) throws Exception {
		return app().permission(phone, PERSON);
	}

	private Phone signIn() throws Exception {
		return app().signIn(PERSON, "iPhone 15");
	}

	private HttpResponse<String> create(Phone phone, String body) throws Exception {
		return post(phone, PATH, body);
	}

	private HttpResponse<String> post(Phone phone, String path, String body) throws Exception {
		return app().post(path, body, phone.accessToken());
	}

	private HttpResponse<String> list(Phone phone) throws Exception {
		return app().call("GET", PATH, "", phone.accessToken());
	}

	private LoginFlow app() {
		return new LoginFlow(port, google);
	}

}
