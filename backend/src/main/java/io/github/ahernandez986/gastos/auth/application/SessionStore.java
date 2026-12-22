package io.github.ahernandez986.gastos.auth.application;

import java.time.Instant;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.domain.DeviceName;

public interface SessionStore {

	/** Creates the session with its first refresh token, and returns its identifier. */
	UUID open(UUID userId, DeviceName device, byte[] refreshTokenHash, Instant now, Instant expiresAt);

}
