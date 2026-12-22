package io.github.ahernandez986.gastos.auth.application;

import java.time.Instant;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.domain.DeviceName;
import io.github.ahernandez986.gastos.auth.domain.SecurityEventType;

/** The only way to write security events. They never hold an email, a token or an IP address. */
public interface SecurityEvents {

	void write(SecurityEventType type, UUID userId, UUID sessionId, DeviceName device, Instant now);

}
