package io.github.ahernandez986.gastos.auth.application;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.domain.AccessTokenClaims;
import org.springframework.stereotype.Component;

/** Creates the tokens of a session, the same way in every use case that hands them out. */
@Component
class SessionTokenIssuer {

	/** From the last refresh. A session has no absolute limit. */
	static final Duration SESSION_LIFETIME = Duration.ofDays(30);

	/** gitleaks knows this prefix, so a leaked token is detected. */
	private static final String REFRESH_TOKEN_PREFIX = "cdg_rt_";

	private final AccessTokenSigner signer;

	private final Secrets secrets;

	SessionTokenIssuer(AccessTokenSigner signer, Secrets secrets) {
		this.signer = signer;
		this.secrets = secrets;
	}

	String newRefreshToken() {
		return REFRESH_TOKEN_PREFIX + secrets.random();
	}

	/** @param privacyNoticeVersion the accepted version, or null if the user accepted none */
	SessionTokens issue(UUID userId, UUID sessionId, String privacyNoticeVersion, String refreshToken, Instant now) {
		AccessTokenClaims claims = AccessTokenClaims.forUser(userId, sessionId, privacyNoticeVersion, now);
		return new SessionTokens(signer.sign(claims), Duration.between(claims.issuedAt(), claims.expiresAt()),
				refreshToken);
	}

}
