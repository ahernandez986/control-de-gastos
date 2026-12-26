package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;

import com.nimbusds.jose.util.JSONObjectUtils;
import com.sun.net.httpserver.HttpServer;
import io.github.ahernandez986.apiprobe.ApiProbe;
import io.github.ahernandez986.gastos.auth.UserDeletedEvent;
import io.github.ahernandez986.gastos.auth.adapter.FakeGoogle;
import io.github.ahernandez986.gastos.auth.application.ErrorReports;
import io.github.ahernandez986.gastos.auth.application.ExpiredData;
import io.github.ahernandez986.gastos.auth.application.ExpiredRows;
import io.github.ahernandez986.gastos.auth.application.PurgeExpiredData;
import io.github.ahernandez986.gastos.auth.application.UserStore;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

/**
 * What really leaves towards Sentry (docs/adr/0015-monitoreo-de-errores.md), read from the bytes that
 * a local server receives. The context is closed at the end, because the library is global.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({ BackendIntegrationTests.Database.class, ApiProbe.class, FakeGoogle.Setup.class })
@ExtendWith(OutputCaptureExtension.class)
@DirtiesContext
class ErrorReportsTests {

	private static final String COMMIT = "0123456789abcdef0123456789abcdef01234567";

	private static final List<Sent> SENT = new CopyOnWriteArrayList<>();

	private static final HttpServer SENTRY = startSentry();

	/** The headers of the request and its body, with one JSON document per line. */
	private record Sent(String headers, List<String> lines) {

		Map<String, Object> event() {
			// The envelope, the header of its only item and the item.
			assertThat(lines).hasSize(3);
			assertThat(json(lines.get(1))).containsEntry("type", "event");
			return json(lines.get(2));
		}

		String everything() {
			return headers + String.join("\n", lines);
		}

	}

	@TestConfiguration(proxyBeanMethods = false)
	static class FailingListener {

		static volatile UUID failsFor;

		@ApplicationModuleListener
		void on(UserDeletedEvent event) {
			if (event.userId().equals(failsFor)) {
				throw new IllegalStateException(ApiProbe.PRIVATE_TEXT);
			}
		}

	}

	@DynamicPropertySource
	static void production(DynamicPropertyRegistry properties) {
		// The names of the variables of Render, so that application.yml is tested too.
		properties.add("SENTRY_DSN", () -> "http://publickey@localhost:" + SENTRY.getAddress().getPort() + "/1");
		properties.add("SENTRY_TEST_ALERT", () -> true);
		properties.add("RENDER_GIT_COMMIT", () -> COMMIT);
		properties.add("RENDER", () -> true);
	}

	@MockitoSpyBean
	ExpiredData data;

	@MockitoSpyBean
	UserStore users;

	@LocalServerPort
	int port;

	@Autowired
	FakeGoogle google;

	@Autowired
	FakeGoogle.LimitsTime time;

	@Autowired
	ErrorReports reports;

	@Autowired
	PurgeExpiredData purge;

	@Autowired
	ApplicationEventPublisher events;

	@Autowired
	TransactionTemplate transaction;

	@BeforeEach
	void onlyWhatThisTestSends() {
		// Sent when the application started, before any test.
		await().atMost(Duration.ofSeconds(20)).until(() -> testAlert != null || !SENT.isEmpty());
		if (testAlert == null) {
			testAlert = SENT.getFirst();
		}
		SENT.clear();
		time.stop();
	}

	private static Sent testAlert;

	@AfterEach
	void recoverTheLimits() {
		time.resume();
	}

	@AfterAll
	static void stopSentry() {
		SENTRY.stop(0);
	}

	@Test
	void theTestAlertIsAnInventedError() {
		assertThat(types(testAlert.event())).containsExactly(
				"io.github.ahernandez986.gastos.auth.adapter.ErrorReportsConfiguration$TestAlertException");
	}

	/** The whole event, compared with a closed list of fields. */
	@Test
	void anEventOnlySaysWhatFailedAndWhere() throws Exception {
		fail("");

		Map<String, Object> event = onlyOne().event();
		assertThat(event).containsOnlyKeys("event_id", "timestamp", "level", "platform", "release", "environment", "sdk",
				"exception", "contexts");
		assertThat(map(event.get("contexts"))).isEmpty();
		assertThat(event).containsEntry("level", "error")
			.containsEntry("platform", "java")
			.containsEntry("environment", "production");
		assertThat((String) event.get("release")).endsWith("+0123456").doesNotContain(COMMIT);
		assertThat(map(event.get("sdk"))).containsOnlyKeys("name", "version", "packages");
		assertThat(types(event)).containsSubsequence("java.lang.IllegalArgumentException",
				"java.lang.IllegalStateException");
		for (Map<String, Object> exception : exceptions(event)) {
			assertThat(exception).containsOnlyKeys("type", "stacktrace");
			assertThat(map(exception.get("stacktrace"))).containsOnlyKeys("frames");
			assertThat(frames(exception)).isNotEmpty()
				.allSatisfy(frame -> assertThat(new TreeSet<>(frame.keySet()))
					.isSubsetOf("module", "function", "filename", "lineno", "in_app"));
			// The place where it was thrown goes last, which is where Sentry shows it.
			assertThat(frames(exception).getLast().get("function")).isNotEqualTo("run");
		}
		assertThat(frames(exceptions(event).getFirst()).getLast()).containsEntry("module", ApiProbe.class.getName())
			.containsEntry("function", "fail");
	}

	@Test
	void nothingOfTheRequestOrThePersonLeaves() throws Exception {
		LoginFlow.Phone phone = fail("?merchant=COMERCIO%20INVENTADO&amount=123.45");

		assertThat(onlyOne().everything()).contains("ApiProbe")
			.doesNotContain(ApiProbe.PRIVATE_TEXT, "/probe/failure", "merchant", "INVENTADO", "123.45", phone.accessToken(),
					phone.refreshToken(), phone.session().toString(), FakeGoogle.EMAIL,
					"Persona Inventada", "iPhone", "203.0.113.7", "127.0.0.1", "InventedAgent",
					InetAddress.getLocalHost().getHostName(), System.getProperty("user.home"));
	}

	@Test
	void theBodyDoesNotLeave() throws Exception {
		String body = "{\"merchant\":\"COMERCIO INVENTADO\",\"amount\":\"123.45\"}";
		assertThat(app().call("POST", "/probe/failure", body, signIn().accessToken()).statusCode()).isEqualTo(500);

		assertThat(onlyOne().everything()).contains("failReading").doesNotContain("INVENTADO", "123.45", "merchant");
	}

	/** The person returns to the app with an error, so no filter sees it. */
	@Test
	void aLoginThatCannotBeSavedIsReported() throws Exception {
		doThrow(new IllegalStateException(ApiProbe.PRIVATE_TEXT)).when(users).findOrCreate(any(), any());
		LoginFlow flow = app().start();
		assertThat(flow.callback(flow.approved(LoginFlow.person("100000000000000000001", FakeGoogle.EMAIL))).statusCode())
			.isEqualTo(302);

		Sent sent = onlyOne();
		assertThat(types(sent.event())).startsWith("java.lang.IllegalStateException");
		assertThat(sent.everything()).doesNotContain(ApiProbe.PRIVATE_TEXT, FakeGoogle.EMAIL, "Persona Inventada");
	}

	@Test
	void theSameErrorIsSentOncePerHour() throws Exception {
		fail("");
		fail("");
		fail("");
		assertThat(onlyOne().event()).isNotEmpty();

		time.advance(Duration.ofMinutes(61));
		fail("");
		await().atMost(Duration.ofSeconds(10)).until(() -> SENT.size() == 2);
	}

	@Test
	void aRejectedRequestIsNotAnError() throws Exception {
		LoginFlow.Phone phone = signIn();
		assertThat(app().call("GET", "/probe/denied", "", phone.accessToken()).statusCode()).isEqualTo(403);
		assertThat(app().call("GET", "/unknown", "", phone.accessToken()).statusCode()).isEqualTo(404);
		assertThat(app().call("GET", "/api/v1/me", "", "wrong").statusCode()).isEqualTo(401);

		nothingElseArrives();
	}

	@Test
	void aFailedPurgeIsReported() {
		doThrow(new IllegalStateException(ApiProbe.PRIVATE_TEXT)).when(data).delete(any(), any(), anyInt());
		purge.purge(ExpiredRows.SECURITY_EVENTS);
		doReturn(List.of()).when(data).delete(any(), any(), anyInt());

		// Spring translates the errors of the repositories.
		assertThat(types(onlyOne().event())).startsWith("java.lang.IllegalStateException");
		assertThat(SENT.getFirst().everything()).doesNotContain(ApiProbe.PRIVATE_TEXT);
	}

	@Test
	void aFailedListenerIsReportedAndLoggedWithoutItsMessage(CapturedOutput output) {
		UUID user = UUID.randomUUID();
		FailingListener.failsFor = user;

		transaction.executeWithoutResult(status -> events.publishEvent(new UserDeletedEvent(user)));

		Sent sent = onlyOne();
		assertThat(types(sent.event())).containsExactly("java.lang.IllegalStateException");
		assertThat(sent.everything()).contains("FailingListener")
			.doesNotContain(ApiProbe.PRIVATE_TEXT, user.toString());
		assertThat(output).contains("on failed with java.lang.IllegalStateException").doesNotContain(ApiProbe.PRIVATE_TEXT);
	}

	/** An error that contains itself, or without a stack trace, cannot break the request that failed. */
	@Test
	void aStrangeErrorNeverFails() {
		Exception first = new IllegalStateException("a");
		first.initCause(new IllegalArgumentException("b", first));
		first.setStackTrace(new StackTraceElement[0]);
		reports.unexpected(first);
		assertThat(exceptions(onlyOne().event())).hasSizeLessThanOrEqualTo(11);

		SENT.clear();
		reports.unexpected(new AsyncRequestNotUsableException("") {
			@Override
			public StackTraceElement[] getStackTrace() {
				throw new IllegalStateException(ApiProbe.PRIVATE_TEXT);
			}
		});
		nothingElseArrives();
	}

	private LoginFlow app() {
		return new LoginFlow(port, google).with("User-Agent", "InventedAgent").with("CF-Connecting-IP", "203.0.113.7");
	}

	private LoginFlow.Phone signIn() throws Exception {
		return app().signIn(LoginFlow.person("100000000000000000001", FakeGoogle.EMAIL), "iPhone 15");
	}

	private LoginFlow.Phone fail(String query) throws Exception {
		LoginFlow.Phone phone = signIn();
		assertThat(app().call("GET", "/probe/failure" + query, "", phone.accessToken()).statusCode()).isEqualTo(500);
		return phone;
	}

	private static Sent onlyOne() {
		await().atMost(Duration.ofSeconds(10)).until(() -> !SENT.isEmpty());
		await().during(Duration.ofMillis(500)).atMost(Duration.ofSeconds(5)).until(() -> SENT.size() == 1);
		return SENT.getFirst();
	}

	private static void nothingElseArrives() {
		await().during(Duration.ofMillis(700)).atMost(Duration.ofSeconds(5)).until(SENT::isEmpty);
	}

	private static List<String> types(Map<String, Object> event) {
		return exceptions(event).stream().map(exception -> (String) exception.get("type")).toList();
	}

	private static List<Map<String, Object>> exceptions(Map<String, Object> event) {
		return maps(map(event.get("exception")).get("values"));
	}

	private static List<Map<String, Object>> frames(Map<String, Object> exception) {
		return maps(map(exception.get("stacktrace")).get("frames"));
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> map(Object value) {
		return (Map<String, Object>) value;
	}

	private static List<Map<String, Object>> maps(Object values) {
		return ((List<?>) values).stream().map(ErrorReportsTests::map).toList();
	}

	private static Map<String, Object> json(String line) {
		try {
			return JSONObjectUtils.parse(line);
		}
		catch (java.text.ParseException ex) {
			throw new IllegalArgumentException(ex);
		}
	}

	private static HttpServer startSentry() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
			server.createContext("/", exchange -> {
				byte[] body = exchange.getRequestBody().readAllBytes();
				if ("gzip".equals(exchange.getRequestHeaders().getFirst("Content-Encoding"))) {
					body = new GZIPInputStream(new ByteArrayInputStream(body)).readAllBytes();
				}
				// Without the address of this server, which the test chose.
				String headers = exchange.getRequestHeaders()
					.entrySet()
					.stream()
					.filter(header -> !header.getKey().equalsIgnoreCase("Host"))
					.map(Object::toString)
					.collect(Collectors.joining("\n"));
				SENT.add(new Sent(headers, new String(body, StandardCharsets.UTF_8).lines().toList()));
				exchange.sendResponseHeaders(200, -1);
				exchange.close();
			});
			server.start();
			return server;
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
