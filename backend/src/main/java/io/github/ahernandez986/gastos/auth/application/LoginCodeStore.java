package io.github.ahernandez986.gastos.auth.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** One-time codes that the app trades for the tokens of a session. */
public interface LoginCodeStore {

	record NewLoginCode(UUID userId, byte[] codeHash, String codeChallenge, String redirectUri,
			String privacyNoticeVersion, Instant expiresAt) {
	}

	record UsedLoginCode(UUID userId, String codeChallenge) {
	}

	void save(NewLoginCode code);

	/** Marks the code as used. Empty if it is unknown, expired or already used, also at the same time. */
	Optional<UsedLoginCode> use(byte[] codeHash, Instant now);

}
