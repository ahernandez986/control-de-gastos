package io.github.ahernandez986.gastos.auth.application;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.domain.AccessTokenClaims;
import org.springframework.stereotype.Component;

/** Creates the tokens of a session, the same way in every use case that hands them out. */
@Component
class SessionTokenIssuer {

	/** From the login, used or not. Refreshing does not extend it (docs/adr/0004). */
	private static final Duration SESSION_LIFETIME = Duration.ofDays(15);

	/** gitleaks knows this prefix, so a leaked token is detected. */
	private static final String REFRESH_TOKEN_PREFIX = "cdg_rt_";

	private final AccessTokenSigner signer;

	private final Secrets secrets;

	SessionTokenIssuer(AccessTokenSigner signer, Secrets secrets) {
		this.signer = signer;
		this.secrets = secrets;
	}

	/** Tokens hold whole seconds. With a fraction, the session would outlive its last token. */
	static Instant endOfSession(Instant login) {
		return login.truncatedTo(ChronoUnit.SECONDS).plus(SESSION_LIFETIME);
	}

	String newRefreshToken() {
		return REFRESH_TOKEN_PREFIX + secrets.random();
	}

	/** @param privacyNoticeVersion the accepted version, or null if the user accepted none */
	SessionTokens issue(UUID userId, UUID sessionId, String privacyNoticeVersion, Instant sessionEndsAt,
			String refreshToken, Instant now) {
		return issue(AccessTokenClaims.forUser(userId, sessionId, privacyNoticeVersion, sessionEndsAt, now),
				refreshToken);
	}

	SessionTokens issueForDemo(UUID userId, UUID sessionId, Instant demoEndsAt, String refreshToken, Instant now) {
		return issue(AccessTokenClaims.forDemo(userId, sessionId, demoEndsAt, now), refreshToken);
	}

	private SessionTokens issue(AccessTokenClaims claims, String refreshToken) {
		return new SessionTokens(signer.sign(claims), Duration.between(claims.issuedAt(), claims.expiresAt()),
				refreshToken);
	}

}
