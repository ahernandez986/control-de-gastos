package io.github.ahernandez986.gastos.auth.adapter.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.application.CaptureTokenStore;
import io.github.ahernandez986.gastos.auth.domain.DeviceName;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcCaptureTokenStore implements CaptureTokenStore {

	private final JdbcClient jdbc;

	JdbcCaptureTokenStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<StoredCaptureToken> find(UUID userId) {
		return jdbc.sql("SELECT device_name, created_at, last_used_at FROM ingestion_tokens WHERE user_id = :userId")
			.param("userId", userId)
			.query((row, index) -> {
				OffsetDateTime lastUsedAt = row.getObject("last_used_at", OffsetDateTime.class);
				return new StoredCaptureToken(new DeviceName(row.getString("device_name")),
						row.getObject("created_at", OffsetDateTime.class).toInstant(),
						lastUsedAt == null ? null : lastUsedAt.toInstant());
			})
			.optional();
	}

	@Override
	public Optional<UUID> findUser(byte[] hash) {
		return jdbc.sql("SELECT user_id FROM ingestion_tokens WHERE token_hash = :hash")
			.param("hash", hash)
			.query(UUID.class)
			.optional();
	}

	@Override
	public void save(UUID userId, byte[] hash, DeviceName device, Instant now) {
		jdbc.sql("""
				INSERT INTO ingestion_tokens (user_id, token_hash, device_name, created_at)
				VALUES (:userId, :hash, :device, :now)
				""")
			.param("userId", userId)
			.param("hash", hash)
			.param("device", device.value())
			.param("now", now.atOffset(ZoneOffset.UTC))
			.update();
	}

	@Override
	public boolean recordUse(UUID userId, byte[] hash, Instant now) {
		return jdbc.sql("UPDATE ingestion_tokens SET last_used_at = :now WHERE user_id = :userId AND token_hash = :hash")
			.param("now", now.atOffset(ZoneOffset.UTC))
			.param("userId", userId)
			.param("hash", hash)
			.update() == 1;
	}

	@Override
	public boolean delete(UUID userId) {
		return jdbc.sql("DELETE FROM ingestion_tokens WHERE user_id = :userId").param("userId", userId).update() == 1;
	}

}
