package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import com.nimbusds.jose.util.JSONObjectUtils;
import com.nimbusds.jwt.JWTClaimsSet;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import io.github.ahernandez986.gastos.auth.CaptureTokens;
import io.github.ahernandez986.gastos.auth.adapter.FakeGoogle;
import io.github.ahernandez986.gastos.auth.application.PurgeExpiredData;
import io.swagger.v3.parser.OpenAPIV3Parser;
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
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/** The token that Shortcuts uses: who creates it, when it works and what it cannot do (docs/adr/0017). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({ BackendIntegrationTests.Database.class, FakeGoogle.Setup.class })
@ExtendWith(OutputCaptureExtension.class)
class CaptureTokenTests {

	private static final String SUB = "100000000000000000001";

	private static final Consumer<JWTClaimsSet.Builder> PERSON = LoginFlow.person(SUB, FakeGoogle.EMAIL);

	private static final Consumer<JWTClaimsSet.Builder> OTHER = LoginFlow.person("100000000000000000002",
			FakeGoogle.OTHER_EMAIL);

	private static final String PATH = LoginFlow.CAPTURE_TOKEN;

	/** It would delete the expired rows while these tests look at them. */
	@MockitoBean
	PurgeExpiredData purge;

	@LocalServerPort
	int port;

	@Autowired
	CaptureTokens captureTokens;

	@Autowired
	FakeGoogle google;

	@Autowired
	FakeGoogle.MovableClock clock;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	TransactionTemplate transaction;

	private Instant now;

	@BeforeEach
	void emptyTables() {
		jdbc.execute("TRUNCATE users, security_events CASCADE");
		now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
		clock.stopAt(now);
	}

	@AfterEach
	void resetClock() {
		clock.resume();
	}

	// Creating it.

	@Test
	void theTokenIsShownOnceAndStoredAsAHash() throws Exception {
		Phone phone = signIn();
		assertThat(status(phone)).isEmpty();

		HttpResponse<String> response = app().createCaptureToken(phone, app().permission(phone, PERSON));

		assertThat(response.statusCode()).isEqualTo(201);
		assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
		ContractTests.assertResponseMatches(PATH, "POST", response);
		Map<String, Object> created = JSONObjectUtils.parse(response.body());
		String token = (String) created.get("token");
		assertThat(token).matches("cdg_ing_[A-Za-z0-9_-]{43}");
		assertThat(created).containsEntry("deviceName", "iPhone 15").containsEntry("createdAt", now.toString());
		assertThat(jdbc.queryForMap("SELECT * FROM ingestion_tokens")).containsEntry("user_id", phone.user())
			.containsEntry("token_hash", FakeGoogle.sha256(token))
			.containsEntry("last_used_at", null);
		assertThat(status(phone)).isEqualTo(Map.of("deviceName", "iPhone 15", "createdAt", now.toString()));
		assertThat(app().call("GET", PATH, "", phone.accessToken()).body()).doesNotContain("cdg_ing_");
		assertThat(jdbc.queryForMap("SELECT * FROM security_events WHERE type = 'CAPTURE_TOKEN_CREATED'"))
			.containsEntry("user_id", phone.user())
			.containsEntry("session_id", phone.session())
			.containsEntry("device_name", "iPhone 15");
		assertThat(use(token)).contains(phone.user());
	}

	@Test
	void aNewTokenRevokesThePreviousOneAndNotTheOneOfAnother() throws Exception {
		Phone phone = signIn();
		Phone stranger = app().signIn(OTHER, "iPad");
		String ofTheOther = app().captureToken(stranger, OTHER);
		String first = app().captureToken(phone, PERSON);
		use(first);
		// The real clock, because the list shows them by date.
		clock.resume();

		String second = app().captureToken(phone, PERSON);

		assertThat(use(first)).isEmpty();
		assertThat(use(second)).contains(phone.user());
		assertThat(use(ofTheOther)).contains(stranger.user());
		assertThat(count("ingestion_tokens")).isEqualTo(2);
		assertThat(jdbc.queryForList("""
				SELECT type FROM security_events WHERE user_id = ? AND type LIKE 'CAPTURE%' ORDER BY occurred_at
				""", String.class, phone.user()))
			.containsExactly("CAPTURE_TOKEN_CREATED", "CAPTURE_TOKEN_REVOKED", "CAPTURE_TOKEN_CREATED");
		HttpResponse<String> events = app().call("GET", "/api/v1/security-events", "", phone.accessToken());
		ContractTests.assertResponseMatches("/api/v1/security-events", events);
		assertThat(events.body()).contains("CAPTURE_TOKEN_CREATED", "CAPTURE_TOKEN_REVOKED");
	}

	@Test
	void withoutARecentLoginNothingChanges() throws Exception {
		Phone phone = signIn();
		Phone sameUser = signIn();
		Phone stranger = app().signIn(OTHER, "iPad");
		String token = app().captureToken(phone, PERSON);
		String used = app().permission(phone, PERSON);
		assertThat(app().deleteAccount(sameUser, used).statusCode()).as("of another session").isEqualTo(403);
		String permission = app().permission(phone, PERSON);
		jdbc.update("UPDATE reauthentication_permissions SET used_at = now() WHERE permission_hash = ?",
				FakeGoogle.sha256(used));
		String before = everything();

		for (String wrong : new String[] { null, "", "invented", FakeGoogle.random(), used }) {
			assertRequired(app().createCaptureToken(phone, wrong));
		}
		assertRequired(app().createCaptureToken(sameUser, permission));
		assertRequired(app().createCaptureToken(stranger, permission));
		clock.stopAt(now.plus(Duration.ofMinutes(5)));
		assertRequired(app().createCaptureToken(phone, permission));

		assertThat(everything()).isEqualTo(before);
		assertThat(use(token)).contains(phone.user());
	}

	/** One permission allows one action. */
	@Test
	void thePermissionWorksOnce() throws Exception {
		Phone phone = signIn();
		String permission = app().permission(phone, PERSON);
		assertThat(app().createCaptureToken(phone, permission).statusCode()).isEqualTo(201);

		assertRequired(app().createCaptureToken(phone, permission));
		assertThat(app().deleteAccount(phone, permission).statusCode()).isEqualTo(403);
	}

	@Test
	void aDemoHasNoToken() throws Exception {
		Phone demo = Phone.of(app().startDemo("iPhone 15"));
		String before = everything();

		for (String permission : new String[] { null, FakeGoogle.random() }) {
			HttpResponse<String> response = app().createCaptureToken(demo, permission);
			assertThat(response.statusCode()).isEqualTo(403);
			assertThat(response.body()).doesNotContain("\"type\"");
			ContractTests.assertResponseMatches(PATH, "POST", response);
		}
		assertThat(status(demo)).isEmpty();
		assertThat(revoke(demo)).isEqualTo(204);
		assertThat(everything()).isEqualTo(before);
	}

	// Using it.

	@Test
	void theLastUseIsRecorded() throws Exception {
		Phone phone = signIn();
		String token = app().captureToken(phone, PERSON);
		clock.stopAt(now.plusSeconds(90));

		use(token);

		assertThat(status(phone)).containsEntry("lastUsedAt", now.plusSeconds(90).toString());
	}

	/** It neither expires nor depends on the session that created it. */
	@Test
	void theTokenOutlivesTheSession() throws Exception {
		Phone phone = signIn();
		String token = app().captureToken(phone, PERSON);
		app().post("/api/v1/auth/logout", "", phone.accessToken());
		jdbc.update("DELETE FROM sessions");
		clock.stopAt(now.plus(Duration.ofDays(3650)));

		assertThat(use(token)).contains(phone.user());
	}

	@Test
	void aRevokedTokenStopsWorkingAndRevokingAgainChangesNothing() throws Exception {
		Phone phone = signIn();
		String token = app().captureToken(phone, PERSON);
		// Any session of the user can stop it.
		Phone tablet = app().signIn(PERSON, "iPad");

		assertThat(revoke(tablet)).isEqualTo(204);

		assertThat(use(token)).isEmpty();
		assertThat(status(phone)).isEmpty();
		assertThat(jdbc.queryForMap("SELECT * FROM security_events WHERE type = 'CAPTURE_TOKEN_REVOKED'"))
			.containsEntry("session_id", tablet.session())
			.containsEntry("device_name", "iPad");
		String before = everything();
		assertThat(revoke(tablet)).isEqualTo(204);
		assertThat(everything()).isEqualTo(before);
	}

	@Test
	void theTokenOfADeletedAccountStopsWorking() throws Exception {
		Phone phone = signIn();
		String token = app().captureToken(phone, PERSON);

		assertThat(app().deleteAccount(phone, app().permission(phone, PERSON)).statusCode()).isEqualTo(204);

		assertThat(use(token)).isEmpty();
		assertThat(count("ingestion_tokens")).isZero();
	}

	/** The list decides on each use, so the token works again if the email returns to it. */
	@Test
	void theTokenOfAnEmailOutsideTheListDoesNotWork() throws Exception {
		Phone phone = signIn();
		String token = app().captureToken(phone, PERSON);
		jdbc.update("UPDATE user_identities SET email = 'correo_retirado@gmail.com'");

		assertThat(use(token)).isEmpty();
		assertThat(status(phone)).doesNotContainKey("lastUsedAt");

		jdbc.update("UPDATE user_identities SET email = ?", FakeGoogle.EMAIL);
		assertThat(use(token)).contains(phone.user());
	}

	/** A new notice stops the app, and not the purchases that are still arriving. */
	@Test
	void theTokenWorksWithoutTheCurrentNotice() throws Exception {
		Phone phone = signIn();
		String token = app().captureToken(phone, PERSON);
		assertThat(jdbc.update("UPDATE users SET privacy_notice_version = '1'")).isEqualTo(1);

		assertThat(use(token)).contains(phone.user());
	}

	@Test
	void nothingElseWorksInItsPlace() throws Exception {
		Phone phone = signIn();
		String token = app().captureToken(phone, PERSON);
		String random = token.substring("cdg_ing_".length());

		for (String wrong : new String[] { null, "", phone.accessToken(), phone.refreshToken(), random,
				"cdg_rt_" + random, "cdg_ing_" + FakeGoogle.random(), token + "x", " " + token,
				token.substring(0, token.length() - 1), token.toUpperCase() }) {
			assertThat(use(wrong)).as(wrong).isEmpty();
		}
		// Even if the hash of another kind of token were in the table.
		jdbc.update("UPDATE ingestion_tokens SET token_hash = ?", FakeGoogle.sha256(phone.refreshToken()));
		assertThat(use(phone.refreshToken())).isEmpty();
	}

	/** A lock that ends before the write would protect nothing. */
	@Test
	void theUseNeedsTheTransactionOfTheWrite() {
		assertThatThrownBy(() -> captureTokens.useAndLockUser("cdg_ing_" + FakeGoogle.random()))
			.isInstanceOf(IllegalTransactionStateException.class);
	}

	// What it cannot do.

	/** Every route of the contract that needs a session, also the ones of later tasks. */
	@Test
	void theTokenOpensNoOtherRoute() throws Exception {
		Phone phone = signIn();
		String token = app().captureToken(phone, PERSON);
		String before = everything();
		int routes = 0;

		for (var path : new OpenAPIV3Parser().read("../api/openapi.yaml").getPaths().entrySet()) {
			for (var operation : path.getValue().readOperationsMap().entrySet()) {
				boolean ownRoute = path.getKey().equals(LoginFlow.INGESTIONS) && operation.getKey().name().equals("POST");
				if (ownRoute || operation.getValue().getSecurity() != null && operation.getValue().getSecurity().isEmpty()) {
					continue;
				}
				String address = path.getKey().replace("{period}", "1").replaceAll("\\{\\w+}", UUID.randomUUID().toString());
				assertThat(app().call(operation.getKey().name(), address, "", token).statusCode())
					.as(operation.getKey() + " " + path.getKey())
					.isEqualTo(401);
				routes++;
			}
		}
		assertThat(routes).isGreaterThan(30);
		assertThat(app().post(LoginFlow.REFRESH, LoginFlow.refreshBody(token), null).statusCode()).isIn(400, 401);
		assertThat(everything()).isEqualTo(before);
	}

	/** The list in memory is empty after a restart, so only the database knows. */
	@ParameterizedTest
	@ValueSource(strings = { "GET", "POST", "DELETE" })
	void aClosedSessionNeitherReadsNorChangesTheToken(String method) throws Exception {
		Phone phone = signIn();
		app().captureToken(phone, PERSON);
		String permission = app().permission(phone, PERSON);
		jdbc.update("UPDATE sessions SET revoked_at = started_at, revocation_reason = 'SIGNED_OUT'");
		String before = everything();

		HttpResponse<String> response = method.equals("POST") ? app().createCaptureToken(phone, permission)
				: app().call(method, PATH, "", phone.accessToken());

		assertThat(response.statusCode()).isEqualTo(401);
		ContractTests.assertResponseMatches(PATH, method, response);
		assertThat(everything()).isEqualTo(before);
	}

	// Simultaneous actions.

	@Test
	void twoSimultaneousCreationsLeaveOneTokenThatWorks() throws Exception {
		Phone phone = signIn();
		Phone tablet = app().signIn(PERSON, "iPad");
		String ofThePhone = app().permission(phone, PERSON);
		String ofTheTablet = app().permission(tablet, PERSON);

		List<HttpResponse<String>> responses = afterHolding("SELECT id FROM users FOR UPDATE",
				List.of(() -> app().createCaptureToken(phone, ofThePhone),
						() -> app().createCaptureToken(tablet, ofTheTablet)));

		assertThat(responses).extracting(HttpResponse::statusCode).containsExactly(201, 201);
		assertThat(count("ingestion_tokens")).isEqualTo(1);
		int working = 0;
		for (HttpResponse<String> response : responses) {
			working += use((String) JSONObjectUtils.parse(response.body()).get("token")).isPresent() ? 1 : 0;
		}
		assertThat(working).isEqualTo(1);
		assertThat(count("security_events WHERE type = 'CAPTURE_TOKEN_REVOKED'")).isEqualTo(1);
	}

	/** Until the write ends, neither the account nor the token can disappear. */
	@ParameterizedTest
	@ValueSource(strings = { "delete the account", "revoke", "replace" })
	void whatEndsTheTokenWaitsForACaptureInProgress(String ending) throws Exception {
		Phone phone = signIn();
		String token = app().captureToken(phone, PERSON);
		String permission = app().permission(phone, PERSON);
		CountDownLatch captured = new CountDownLatch(1);
		CountDownLatch written = new CountDownLatch(1);
		try (var threads = Executors.newFixedThreadPool(2)) {
			Future<Optional<UUID>> capture = threads.submit(() -> transaction.execute(status -> {
				Optional<UUID> user = captureTokens.useAndLockUser(token);
				captured.countDown();
				await(written);
				return user;
			}));
			await(captured);
			Future<HttpResponse<String>> end = threads.submit(() -> switch (ending) {
				case "revoke" -> app().call("DELETE", PATH, "", phone.accessToken());
				case "replace" -> app().createCaptureToken(phone, permission);
				default -> app().deleteAccount(phone, permission);
			});
			try {
				waitForLocks(1);
				assertThat(end.isDone()).isFalse();
			}
			finally {
				written.countDown();
			}
			assertThat(capture.get()).contains(phone.user());
			assertThat(end.get().statusCode()).isEqualTo(ending.equals("replace") ? 201 : 204);
		}
		assertThat(use(token)).isEmpty();
	}

	/** The capture found the token before it disappeared, and must notice it after the wait. */
	@ParameterizedTest
	@ValueSource(strings = { "DELETE FROM users", "DELETE FROM ingestion_tokens",
			"UPDATE ingestion_tokens SET token_hash = sha256('another')" })
	void aCaptureThatWaitedDoesNotUseATokenThatEnded(String ending) throws Exception {
		Phone phone = signIn();
		String token = app().captureToken(phone, PERSON);
		try (var threads = Executors.newFixedThreadPool(1)) {
			Future<Optional<UUID>> capture = transaction.execute(status -> {
				jdbc.queryForList("SELECT id FROM users FOR UPDATE");
				Future<Optional<UUID>> waiting = threads.submit(() -> use(token));
				waitForLocks(1);
				jdbc.update(ending);
				return waiting;
			});
			assertThat(capture.get()).isEmpty();
		}
	}

	@Test
	void nothingPrivateReachesTheLogs(CapturedOutput output) throws Exception {
		Phone phone = signIn();
		String permission = app().permission(phone, PERSON);
		String token = (String) JSONObjectUtils.parse(app().createCaptureToken(phone, permission).body()).get("token");
		use(token);
		app().call("GET", PATH, "", token);
		app().createCaptureToken(phone, permission);
		revoke(phone);
		use(token);

		assertThat(output.getAll()).doesNotContain(token, token.substring(8), "cdg_ing_", permission,
				phone.accessToken(), FakeGoogle.EMAIL, SUB, phone.user().toString());
	}

	private LoginFlow app() {
		return new LoginFlow(port, google);
	}

	private Phone signIn() throws Exception {
		return app().signIn(PERSON, "iPhone 15");
	}

	/** Like a capture that writes nothing. */
	private Optional<UUID> use(String token) {
		return transaction.execute(status -> captureTokens.useAndLockUser(token));
	}

	private int revoke(Phone phone) throws Exception {
		HttpResponse<String> response = app().call("DELETE", PATH, "", phone.accessToken());
		ContractTests.assertResponseMatches(PATH, "DELETE", response);
		return response.statusCode();
	}

	/** Empty without a token. */
	private Map<String, Object> status(Phone phone) throws Exception {
		HttpResponse<String> response = app().call("GET", PATH, "", phone.accessToken());
		assertThat(response.statusCode()).isEqualTo(200);
		ContractTests.assertResponseMatches(PATH, response);
		Map<String, Object> body = JSONObjectUtils.parse(response.body());
		return body.isEmpty() ? body : JSONObjectUtils.getJSONObject(body, "active");
	}

	private static void assertRequired(HttpResponse<String> response) throws Exception {
		assertThat(response.statusCode()).isEqualTo(403);
		assertThat(JSONObjectUtils.parse(response.body())).containsEntry("type", "/problems/reauthentication-required");
		ContractTests.assertResponseMatches(PATH, "POST", response);
	}

	private int count(String from) {
		return jdbc.queryForObject("SELECT count(*) FROM " + from, Integer.class);
	}

	/** Every row that these routes could change. */
	private String everything() {
		StringBuilder rows = new StringBuilder();
		for (String table : List.of("users", "sessions", "ingestion_tokens", "security_events",
				"reauthentication_permissions")) {
			rows.append(table)
				.append(jdbc.queryForList("SELECT to_jsonb(t)::text FROM " + table + " t ORDER BY 1", String.class));
		}
		return rows.toString();
	}

	/** Runs the actions while another transaction holds the rows, and lets them go when all of them wait. */
	private List<HttpResponse<String>> afterHolding(String rows, List<Callable<HttpResponse<String>>> actions)
			throws Exception {
		try (var threads = Executors.newFixedThreadPool(actions.size())) {
			List<Future<HttpResponse<String>>> futures = transaction.execute(status -> {
				jdbc.queryForList(rows);
				List<Future<HttpResponse<String>>> waiting = actions.stream().map(threads::submit).toList();
				waitForLocks(actions.size());
				return waiting;
			});
			List<HttpResponse<String>> answers = new ArrayList<>();
			for (Future<HttpResponse<String>> future : futures) {
				answers.add(future.get());
			}
			return answers;
		}
	}

	private void waitForLocks(int waiting) {
		Instant limit = Instant.now().plusSeconds(20);
		while (count("pg_locks WHERE NOT granted") < waiting) {
			assertThat(Instant.now()).as("every action waits").isBefore(limit);
			try {
				Thread.sleep(10);
			}
			catch (InterruptedException ex) {
				throw new IllegalStateException(ex);
			}
		}
	}

	private static void await(CountDownLatch latch) {
		try {
			assertThat(latch.await(20, TimeUnit.SECONDS)).isTrue();
		}
		catch (InterruptedException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
