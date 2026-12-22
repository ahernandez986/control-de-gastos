package io.github.ahernandez986.gastos.auth.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.domain.AccessTokenClaims;
import io.github.ahernandez986.gastos.auth.domain.DeviceName;
import io.github.ahernandez986.gastos.auth.domain.SecurityEventType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Trades a login code for the tokens of a new session. */
@Service
public class ExchangeLoginCode {

	static final Duration SESSION_LIFETIME = Duration.ofDays(30);

	/** gitleaks knows this prefix, so a leaked token is detected. */
	private static final String REFRESH_TOKEN_PREFIX = "cdg_rt_";

	private final LoginCodeStore codes;

	private final SessionStore sessions;

	private final SecurityEvents events;

	private final AccessTokenSigner signer;

	private final Secrets secrets;

	private final Clock clock;

	ExchangeLoginCode(LoginCodeStore codes, SessionStore sessions, SecurityEvents events, AccessTokenSigner signer,
			Secrets secrets, Clock clock) {
		this.codes = codes;
		this.sessions = sessions;
		this.events = events;
		this.signer = signer;
		this.secrets = secrets;
		this.clock = clock;
	}

	/**
	 * Empty if the code or the verifier is not valid. It does not throw, because that would undo the
	 * use of the code: a wrong verifier also spends it, so a stolen code allows a single attempt.
	 */
	@Transactional
	public Optional<SessionTokens> exchange(String code, String codeVerifier, DeviceName device) {
		Instant now = clock.instant();
		return codes.use(secrets.hash(code), now)
			.filter(used -> secrets.matchesChallenge(codeVerifier, used.codeChallenge()))
			.map(used -> openSession(used.userId(), device, now));
	}

	private SessionTokens openSession(UUID userId, DeviceName device, Instant now) {
		String refreshToken = REFRESH_TOKEN_PREFIX + secrets.random();
		UUID sessionId = sessions.open(userId, device, secrets.hash(refreshToken), now, now.plus(SESSION_LIFETIME));
		events.write(SecurityEventType.SIGNED_IN, userId, sessionId, device, now);
		// Nobody has accepted a privacy notice until task 2.12 publishes it, so the token says none.
		AccessTokenClaims claims = AccessTokenClaims.forUser(userId, sessionId, null, now);
		return new SessionTokens(signer.sign(claims), Duration.between(claims.issuedAt(), claims.expiresAt()),
				refreshToken);
	}

}
