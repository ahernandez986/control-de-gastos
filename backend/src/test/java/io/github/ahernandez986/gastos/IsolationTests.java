package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;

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
 * needs a token must have an attack here, so a new one without it fails. The public ones have no
 * user: each accepts only a secret, and the tests of the login cover them.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({ BackendIntegrationTests.Database.class, FakeGoogle.Setup.class })
class IsolationTests {

	private static final String SESSIONS = "/api/v1/sessions";

	private static final String EVENTS = "/api/v1/security-events";

	private static final String ACCEPTANCE = "/api/v1/me/privacy-acceptance";

	private static final String OLD_NOTICE = "invented-0";

	/** One user with everything that the attacks try to reach. The secrets are null in a demo. */
	private record Person(boolean demo, String device, Phone phone, String reauthenticationCode, String verifier,
			String permission) {
	}

	private interface Attack {

		void run(Person attacker, Person victim) throws Exception;

	}

	/** What each attack sends, by operation of the contract. */
	private final Map<String, Attack> attacks = new TreeMap<>(Map.of(
			"GET " + LoginFlow.ME, this::readTheProfile,
			"DELETE " + LoginFlow.ME, this::deleteTheAccount,
			"POST " + ACCEPTANCE, this::acceptTheNotice,
			"GET " + SESSIONS, this::listTheSessions,
			"DELETE " + SESSIONS + "/{id}", this::closeTheSession,
			"POST " + SESSIONS + "/revoke-others", this::closeTheOtherSessions,
			"GET " + EVENTS, this::listTheEvents,
			"POST /api/v1/auth/logout", this::signOut,
			"POST " + LoginFlow.REAUTH, this::askForAReauthentication,
			"POST " + LoginFlow.REAUTH_EXCHANGE, this::exchangeTheCode));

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

	@ParameterizedTest(name = "attacker is a demo: {0}, victim is a demo: {1}")
	@CsvSource({ "false, false", "true, false", "false, true", "true, true" })
	void nobodyReachesTheDataOfAnother(boolean attackerIsDemo, boolean victimIsDemo) throws Exception {
		for (var attack : attacks.entrySet()) {
			jdbc.execute("TRUNCATE users, security_events CASCADE");
			Person attacker = person(attackerIsDemo, "100000000000000000001", FakeGoogle.EMAIL, "Atacante");
			Person victim = person(victimIsDemo, "100000000000000000002", FakeGoogle.OTHER_EMAIL, "Victima");
			jdbc.update("UPDATE users SET privacy_notice_version = ? WHERE NOT is_demo", OLD_NOTICE);
			Map<String, List<String>> before = rowsOf(victim);

			attack.getValue().run(attacker, victim);

			assertThat(rowsOf(victim)).as(attack.getKey()).isEqualTo(before);
			// A session closed only in memory would leave the rows as they were.
			assertThat(call("GET", LoginFlow.ME, victim).statusCode()).as(attack.getKey()).isEqualTo(200);
			assertThat(app().post(LoginFlow.REFRESH, LoginFlow.refreshBody(victim.phone().refreshToken()), null)
				.statusCode()).as(attack.getKey()).isEqualTo(200);
		}
	}

	// The attacks. Each one also checks that the operation works for its own user.

	private void readTheProfile(Person attacker, Person victim) throws Exception {
		HttpResponse<String> response = read(LoginFlow.ME, attacker, victim);

		Map<String, Object> profile = JSONObjectUtils.parse(response.body());
		assertThat(profile).containsEntry("demo", attacker.demo());
		assertThat(profile.get("email")).isEqualTo(attacker.demo() ? null : FakeGoogle.EMAIL);
	}

	private void listTheSessions(Person attacker, Person victim) throws Exception {
		assertThat(read(SESSIONS, attacker, victim).body()).contains(attacker.phone().session().toString());
	}

	private void listTheEvents(Person attacker, Person victim) throws Exception {
		assertThat(read(EVENTS, attacker, victim).body()).contains(attacker.device());
	}

	private void closeTheSession(Person attacker, Person victim) throws Exception {
		UUID unknown = UUID.randomUUID();
		UUID foreign = victim.phone().session();

		HttpResponse<String> ofTheVictim = call("DELETE", SESSIONS + "/" + foreign, attacker);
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
		assertThat(call("POST", SESSIONS + "/revoke-others", attacker).statusCode()).isEqualTo(204);
	}

	private void signOut(Person attacker, Person victim) throws Exception {
		assertThat(call("POST", "/api/v1/auth/logout", attacker).statusCode()).isEqualTo(204);
	}

	private void acceptTheNotice(Person attacker, Person victim) throws Exception {
		HttpResponse<String> response = app().post(ACCEPTANCE, "{\"version\":\"" + LoginFlow.NOTICE + "\"}",
				attacker.phone().accessToken());

		assertThat(response.statusCode()).isEqualTo(attacker.demo() ? 403 : 204);
		assertThat(jdbc.queryForObject("SELECT privacy_notice_version FROM users WHERE id = ?", String.class,
				attacker.phone().user())).isEqualTo(attacker.demo() ? null : LoginFlow.NOTICE);
	}

	private void askForAReauthentication(Person attacker, Person victim) throws Exception {
		LoginFlow app = app();

		assertThat(app.post(LoginFlow.REAUTH, app.reauthenticationBody(), attacker.phone().accessToken()).statusCode())
			.isEqualTo(attacker.demo() ? 403 : 200);
	}

	/** The attacker even has the verifier. */
	private void exchangeTheCode(Person attacker, Person victim) throws Exception {
		if (!victim.demo()) {
			assertThat(app().exchangeReauthentication(attacker.phone(), victim.reauthenticationCode(), victim.verifier())
				.statusCode()).isEqualTo(attacker.demo() ? 403 : 400);
		}
		if (!attacker.demo()) {
			assertThat(app()
				.exchangeReauthentication(attacker.phone(), attacker.reauthenticationCode(), attacker.verifier())
				.statusCode()).isEqualTo(200);
		}
	}

	private void deleteTheAccount(Person attacker, Person victim) throws Exception {
		if (!victim.demo()) {
			assertThat(app().deleteAccount(attacker.phone(), victim.permission()).statusCode()).isEqualTo(403);
		}
		assertThat(call("GET", LoginFlow.ME, attacker).statusCode()).isEqualTo(200);
		assertThat(app().deleteAccount(attacker.phone(), attacker.permission()).statusCode())
			.isEqualTo(attacker.demo() ? 403 : 204);
	}

	/** The user never comes from the request. */
	private HttpResponse<String> read(String path, Person attacker, Person victim) throws Exception {
		UUID user = victim.phone().user();
		HttpResponse<String> response = call("GET", path + "?userId=" + user + "&user_id=" + user, attacker);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).doesNotContain(victim.device(), user.toString(),
				victim.phone().session().toString(), FakeGoogle.OTHER_EMAIL);
		return response;
	}

	// The two users.

	private Person person(boolean demo, String sub, String email, String device) throws Exception {
		if (demo) {
			return new Person(true, device, Phone.of(app().startDemo(device)), null, null, null);
		}
		Consumer<JWTClaimsSet.Builder> person = LoginFlow.person(sub, email);
		app().signIn(person, device + " 2");
		Phone phone = app().signIn(person, device);
		String permission = app().permission(phone, person);
		app().requestReauthentication(phone);
		LoginFlow pending = app();
		return new Person(false, device, phone, pending.reauthenticationCode(phone, person), pending.verifier,
				permission);
	}

	/** Every table with a user_id, also the ones of later modules, so none is forgotten here. */
	private Map<String, List<String>> rowsOf(Person person) throws Exception {
		UUID user = person.phone().user();
		Map<String, List<String>> rows = new TreeMap<>();
		for (String table : jdbc.queryForList("""
				SELECT table_name FROM information_schema.columns
				WHERE table_schema = 'public' AND column_name = 'user_id'""", String.class)) {
			rows.put(table, rows(table, "user_id = ?", user));
		}
		assertThat(rows).containsKeys("sessions", "security_events", "reauthentication_permissions");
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

	private List<String> rows(String table, String condition, UUID user) {
		return jdbc.queryForList("SELECT to_jsonb(t)::text FROM " + table + " t WHERE " + condition + " ORDER BY 1",
				String.class, user);
	}

	private static boolean needsAToken(Operation operation) {
		return operation.getSecurity() == null || !operation.getSecurity().isEmpty();
	}

	private HttpResponse<String> call(String method, String path, Person person) throws Exception {
		return app().call(method, path, "", person.phone().accessToken());
	}

	private LoginFlow app() {
		return new LoginFlow(port, google);
	}

}
