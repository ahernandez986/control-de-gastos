package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.sql.SQLException;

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
		}
		registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
		registry.add("spring.datasource.username", () -> APP_ROLE);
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
		assertThat(jdbc.queryForObject("""
				SELECT has_table_privilege('event_publication', 'SELECT, INSERT, UPDATE, DELETE')
				""", Boolean.class)).isTrue();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM event_publication", Integer.class)).isZero();
	}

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

}
