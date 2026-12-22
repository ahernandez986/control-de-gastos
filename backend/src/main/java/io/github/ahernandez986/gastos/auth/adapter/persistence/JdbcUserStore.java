package io.github.ahernandez986.gastos.auth.adapter.persistence;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.application.GoogleAccount;
import io.github.ahernandez986.gastos.auth.application.UserStore;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcUserStore implements UserStore {

	/** The contract requires a name, and Google may not send one. */
	private static final String UNKNOWN_NAME = "Usuario";

	private final JdbcClient jdbc;

	JdbcUserStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public UUID findOrCreate(GoogleAccount account, Instant now) {
		return updateEmail(account).orElseGet(() -> create(account, now));
	}

	private Optional<UUID> updateEmail(GoogleAccount account) {
		return jdbc.sql("""
				UPDATE user_identities SET email = :email
				WHERE provider = 'GOOGLE' AND sub = :sub
				RETURNING user_id
				""")
			.param("email", account.email())
			.param("sub", account.sub())
			.query(UUID.class)
			.optional();
	}

	private UUID create(GoogleAccount account, Instant now) {
		UUID userId = UUID.randomUUID();
		String name = account.name() == null || account.name().isBlank() ? UNKNOWN_NAME : account.name();
		jdbc.sql("INSERT INTO users (id, name, is_demo, created_at) VALUES (:id, :name, FALSE, :now)")
			.param("id", userId)
			.param("name", name)
			.param("now", now.atOffset(ZoneOffset.UTC))
			.update();
		int created = jdbc.sql("""
				INSERT INTO user_identities (id, user_id, provider, sub, email)
				VALUES (:id, :userId, 'GOOGLE', :sub, :email)
				ON CONFLICT (provider, sub) DO NOTHING
				""")
			.param("id", UUID.randomUUID())
			.param("userId", userId)
			.param("sub", account.sub())
			.param("email", account.email())
			.update();
		if (created == 1) {
			return userId;
		}
		// Another first login of the same person finished in between.
		jdbc.sql("DELETE FROM users WHERE id = :id").param("id", userId).update();
		return updateEmail(account).orElseThrow();
	}

}
