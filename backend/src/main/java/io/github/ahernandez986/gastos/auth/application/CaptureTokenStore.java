package io.github.ahernandez986.gastos.auth.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.domain.DeviceName;

/** At most one token per user, kept only as a hash. */
public interface CaptureTokenStore {

	/** @param lastUsedAt null if it was never used */
	record StoredCaptureToken(DeviceName device, Instant createdAt, Instant lastUsedAt) {
	}

	Optional<StoredCaptureToken> find(UUID userId);

	Optional<UUID> findUser(byte[] hash);

	/** The user must have no token. */
	void save(UUID userId, byte[] hash, DeviceName device, Instant now);

	/** Returns false if the user has another token or none. */
	boolean recordUse(UUID userId, byte[] hash, Instant now);

	/** Returns false if there was none. */
	boolean delete(UUID userId);

}
