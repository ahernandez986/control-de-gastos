package io.github.ahernandez986.gastos.auth.adapter.persistence;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.application.SessionStore;
import io.github.ahernandez986.gastos.auth.domain.DeviceName;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSessionStore implements SessionStore {

	private final JdbcClient jdbc;

	JdbcSessionStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public UUID open(UUID userId, DeviceName device, byte[] refreshTokenHash, Instant now, Instant expiresAt) {
		UUID sessionId = UUID.randomUUID();
		jdbc.sql("""
				INSERT INTO sessions (id, user_id, device_name, started_at, last_used_at, expires_at)
				VALUES (:id, :userId, :device, :now, :now, :expiresAt)
				""")
			.param("id", sessionId)
			.param("userId", userId)
			.param("device", device.value())
			.param("now", now.atOffset(ZoneOffset.UTC))
			.param("expiresAt", expiresAt.atOffset(ZoneOffset.UTC))
			.update();
		jdbc.sql("""
				INSERT INTO refresh_tokens (id, session_id, token_hash, state, expires_at)
				VALUES (:id, :sessionId, :hash, 'ACTIVE', :expiresAt)
				""")
			.param("id", UUID.randomUUID())
			.param("sessionId", sessionId)
			.param("hash", refreshTokenHash)
			.param("expiresAt", expiresAt.atOffset(ZoneOffset.UTC))
			.update();
		return sessionId;
	}

}
