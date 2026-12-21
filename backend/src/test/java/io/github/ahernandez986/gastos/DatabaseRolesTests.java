package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.output.MigrateResult;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Production setup: Flyway migrates with the owner role and the application uses a role limited to data. */
@SpringBootTest
class DatabaseRolesTests {

	private static final String APP_ROLE = "gastos_runtime";

	private static final String APP_PASSWORD = "invented-test-password";

	private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(PostgresImage.NAME);

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry registry) throws SQLException {
		POSTGRES.start();
		try (var connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
				POSTGRES.getPassword()); var statement = connection.createStatement()) {
			statement.execute("CREATE ROLE " + APP_ROLE + " LOGIN PASSWORD '" + APP_PASSWORD + "'");
			// Like Neon: databases do not let every role connect.
			statement.execute("REVOKE CONNECT ON DATABASE " + POSTGRES.getDatabaseName() + " FROM PUBLIC");
		}
		registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
		registry.add("spring.datasource.username", () -> APP_ROLE);
		registry.add("DB_USERNAME", () -> APP_ROLE);
		registry.add("spring.datasource.password", () -> APP_PASSWORD);
		registry.add("spring.flyway.user", POSTGRES::getUsername);
		registry.add("spring.flyway.password", POSTGRES::getPassword);
	}

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void applicationConnectsWithTheLimitedRole() {
		assertThat(jdbc.queryForObject("SELECT current_user", String.class)).isEqualTo(APP_ROLE);
		assertThat(jdbc.queryForObject("SELECT tableowner FROM pg_tables WHERE tablename = 'event_publication'",
				String.class))
			.isEqualTo(POSTGRES.getUsername());
	}

	@Test
	void applicationRoleCanUseTheData() {
		// has_table_privilege is true if any listed privilege is held, so each one is checked alone.
		for (String privilege : new String[] { "SELECT", "INSERT", "UPDATE", "DELETE" }) {
			assertThat(jdbc.queryForObject("SELECT has_table_privilege('event_publication', ?)", Boolean.class,
					privilege))
				.as(privilege)
				.isTrue();
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM event_publication", Integer.class)).isZero();
	}

	/** PostgreSQL already forbids these to a role that does not own the tables; kept to state the intent. */
	@Test
	void applicationRoleCannotChangeTheSchema() {
		assertThatThrownBy(() -> jdbc.execute("CREATE TABLE intruder (id int)")).isInstanceOf(DataAccessException.class)
			.hasMessageContaining("permission denied");
		assertThatThrownBy(() -> jdbc.execute("DROP TABLE event_publication")).isInstanceOf(DataAccessException.class)
			.hasMessageContaining("must be owner");
		assertThatThrownBy(() -> jdbc.execute("TRUNCATE event_publication")).isInstanceOf(DataAccessException.class)
			.hasMessageContaining("permission denied");
	}

	@Test
	void applicationRoleCannotReadOrRewriteTheMigrationHistory() {
		assertThatThrownBy(() -> jdbc.queryForList("SELECT * FROM flyway_schema_history"))
			.isInstanceOf(DataAccessException.class)
			.hasMessageContaining("permission denied");
	}

	@Test
	void grantsCanRunAgainOnTheNextStart() {
		assertThat(migrate(APP_ROLE).success).isTrue();
		assertThat(jdbc.queryForObject("SELECT has_table_privilege('event_publication', 'DELETE')", Boolean.class))
			.isTrue();
	}

	@Test
	void startupFailsWhenTheApplicationRoleDoesNotExist() {
		assertThatThrownBy(() -> migrate("missing_role")).isInstanceOf(FlywayException.class)
			.hasMessageContaining("The application role missing_role does not exist");
	}

	@Test
	void startupFailsWhenTheApplicationRoleIsNotAPlainIdentifier() {
		assertThatThrownBy(() -> migrate("bad'; DROP TABLE event_publication; --"))
			.isInstanceOf(FlywayException.class)
			.hasMessageContaining("not a plain PostgreSQL identifier");
		assertThat(jdbc.queryForObject("SELECT to_regclass('event_publication') IS NOT NULL", Boolean.class))
			.isTrue();
	}

	/** Runs Flyway again as the owner, like the next start of the application with another role. */
	private static MigrateResult migrate(String appRole) {
		return Flyway.configure()
			.dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
			.placeholders(Map.of("app_role", appRole))
			.load()
			.migrate();
	}

}
