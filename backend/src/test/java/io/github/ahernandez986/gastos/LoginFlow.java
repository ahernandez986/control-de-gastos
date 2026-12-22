package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import com.nimbusds.jwt.JWTClaimsSet;
import io.github.ahernandez986.gastos.auth.adapter.FakeGoogle;

/** One login, with the parts of the app and of the browser. */
class LoginFlow {

	static final String START = "/api/v1/auth/google/start";

	static final String CALLBACK = "/api/v1/auth/google/callback";

	static final String EXCHANGE = "/api/v1/auth/exchange";

	final String verifier = FakeGoogle.random();

	final String state = FakeGoogle.random();

	private final int port;

	private final FakeGoogle google;

	/** The cookie of the browser, as name=value. */
	String cookie = "";

	/** What the application asked Google. */
	Map<String, String> request;

	LoginFlow(int port, FakeGoogle google) {
		this.port = port;
		this.google = google;
	}

	static Consumer<JWTClaimsSet.Builder> person(String sub, String email) {
		return claims -> claims.subject(sub).claim("email", email).claim("name", "Persona Inventada");
	}

	Map<String, String> startParameters() {
		Map<String, String> parameters = new LinkedHashMap<>();
		parameters.put("redirect_uri", FakeGoogle.APP);
		parameters.put("state", state);
		parameters.put("code_challenge", FakeGoogle.challenge(verifier));
		parameters.put("code_challenge_method", "S256");
		parameters.put("privacy_notice_version", "invented-1");
		return parameters;
	}

	LoginFlow start() throws Exception {
		HttpResponse<String> response = get(START, startParameters());
		assertThat(response.statusCode()).isEqualTo(302);
		request = FakeGoogle.parameters(URI.create(location(response)).getRawQuery());
		cookie = response.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
		return this;
	}

	Map<String, String> approved(Consumer<JWTClaimsSet.Builder> person) throws Exception {
		return Map.of("state", request.get("state"), "code", google.approve(request, person));
	}

	HttpResponse<String> callback(Map<String, String> parameters) throws Exception {
		return get(CALLBACK, parameters);
	}

	/** Completes the login and returns the code that the app receives. */
	String code(Consumer<JWTClaimsSet.Builder> person) throws Exception {
		Map<String, String> returned = returned(start().callback(approved(person)));
		assertThat(returned).containsOnlyKeys("code", "state").containsEntry("state", state);
		return returned.get("code");
	}

	static String location(HttpResponse<String> response) {
		return response.headers().firstValue("Location").orElseThrow();
	}

	static Map<String, String> returned(HttpResponse<String> response) {
		assertThat(response.statusCode()).isEqualTo(302);
		assertThat(location(response)).startsWith(FakeGoogle.APP + "?");
		return FakeGoogle.parameters(location(response).substring(FakeGoogle.APP.length() + 1));
	}

	HttpResponse<String> exchange(String code, String codeVerifier) throws Exception {
		return exchange(body(code, codeVerifier, "iPhone 15"));
	}

	static String body(String code, String codeVerifier, String deviceName) {
		return "{\"code\":\"%s\",\"codeVerifier\":\"%s\",\"deviceName\":\"%s\"}".formatted(code, codeVerifier,
				deviceName);
	}

	HttpResponse<String> exchange(String body) throws Exception {
		return send(HttpRequest.newBuilder(address(EXCHANGE))
			.header("Content-Type", "application/json")
			.POST(BodyPublishers.ofString(body)));
	}

	HttpResponse<String> get(String path, Map<String, String> parameters, String... headers) throws Exception {
		HttpRequest.Builder builder = HttpRequest.newBuilder(address(path + "?" + query(parameters)));
		if (!cookie.isEmpty()) {
			builder.header("Cookie", cookie);
		}
		for (int i = 0; i < headers.length; i += 2) {
			builder.header(headers[i], headers[i + 1]);
		}
		return send(builder);
	}

	static String query(Map<String, String> parameters) {
		return parameters.entrySet()
			.stream()
			.map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
			.collect(Collectors.joining("&"));
	}

	private URI address(String path) {
		return URI.create("http://localhost:" + port + path);
	}

	private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}
	}

}
