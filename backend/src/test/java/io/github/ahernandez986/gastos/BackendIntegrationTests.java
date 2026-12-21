package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BackendIntegrationTests {

	@TestConfiguration(proxyBeanMethods = false)
	static class Database {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return new PostgreSQLContainer(PostgresImage.NAME);
		}

	}

	@LocalServerPort
	int port;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void healthIsUpAndHidesDetails() throws Exception {
		HttpResponse<String> response = get("/actuator/health");

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains("\"status\":\"UP\"").doesNotContain("components", "PostgreSQL");
	}

	@Test
	void otherActuatorEndpointsAreNotExposed() throws Exception {
		assertThat(get("/actuator/env").statusCode()).isEqualTo(404);
	}

	@Test
	void baselineMigrationRunsOnPostgres18() {
		assertThat(jdbc.queryForObject("SELECT current_setting('server_version_num')::int / 10000", Integer.class))
			.isEqualTo(18);
		assertThat(jdbc.queryForObject("SELECT success FROM flyway_schema_history WHERE version = '1'", Boolean.class))
			.isTrue();
		assertThat(jdbc.queryForObject("SELECT obj_description('public'::regnamespace)", String.class))
			.isEqualTo("Control de Gastos");
	}

	// Temporary page of task 2.1 (issue #39); this test leaves with it in the second PR of the task.
	@Test
	void reauthSpikePageIsServedWithItsRestrictions() throws Exception {
		HttpResponse<String> page = get("/spike/reauth.html");
		HttpResponse<String> script = get("/spike/reauth.js");

		assertThat(page.statusCode()).isEqualTo(200);
		assertThat(page.headers().firstValue("Content-Type")).hasValueSatisfying(type -> assertThat(type).startsWith("text/html"));
		assertThat(page.body()).contains("default-src 'none'; script-src 'self'", "content=\"no-referrer\"");
		assertThat(script.statusCode()).isEqualTo(200);
		assertThat(script.headers().firstValue("Content-Type")).hasValueSatisfying(type -> assertThat(type).contains("javascript"));
		assertThat(script.body()).contains("replaceState", "PRIVATE_IPV4", "/--/reauth$").doesNotContain("console.");
	}

	private HttpResponse<String> get(String path) throws Exception {
		try (HttpClient client = HttpClient.newHttpClient()) {
			HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build();
			return client.send(request, HttpResponse.BodyHandlers.ofString());
		}
	}

}
