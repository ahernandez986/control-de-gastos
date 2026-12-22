package io.github.ahernandez986.gastos.auth.adapter.persistence;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.application.SecurityEvents;
import io.github.ahernandez986.gastos.auth.domain.DeviceName;
import io.github.ahernandez986.gastos.auth.domain.SecurityEventType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSecurityEvents implements SecurityEvents {

	private final JdbcClient jdbc;

	JdbcSecurityEvents(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void write(SecurityEventType type, UUID userId, UUID sessionId, DeviceName device, Instant now) {
		jdbc.sql("""
				INSERT INTO security_events (id, user_id, session_id, type, device_name, occurred_at)
				VALUES (:id, :userId, :sessionId, :type, :device, :now)
				""")
			.param("id", UUID.randomUUID())
			.param("userId", userId)
			.param("sessionId", sessionId)
			.param("type", type.name())
			.param("device", device.value())
			.param("now", now.atOffset(ZoneOffset.UTC))
			.update();
	}

}
