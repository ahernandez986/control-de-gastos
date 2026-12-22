package io.github.ahernandez986.gastos.auth.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.application.LoginCodeStore.UsedLoginCode;
import io.github.ahernandez986.gastos.auth.domain.DeviceName;
import io.github.ahernandez986.gastos.auth.domain.SecurityEventType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Trades a login code for the tokens of a new session. */
@Service
public class ExchangeLoginCode {

	private final LoginCodeStore codes;

	private final SessionStore sessions;

	private final UserStore users;

	private final PrivacyNotice notice;

	private final SecurityEvents events;

	private final SessionTokenIssuer tokens;

	private final Secrets secrets;

	private final Clock clock;

	ExchangeLoginCode(LoginCodeStore codes, SessionStore sessions, UserStore users, PrivacyNotice notice,
			SecurityEvents events, SessionTokenIssuer tokens, Secrets secrets, Clock clock) {
		this.codes = codes;
		this.sessions = sessions;
		this.users = users;
		this.notice = notice;
		this.events = events;
		this.tokens = tokens;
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
			.map(used -> openSession(used, device, now));
	}

	private SessionTokens openSession(UsedLoginCode used, DeviceName device, Instant now) {
		UUID userId = used.userId();
		String accepted = acceptedNotice(used, now);
		String refreshToken = tokens.newRefreshToken();
		UUID sessionId = sessions.open(userId, device, secrets.hash(refreshToken), now,
				now.plus(SessionTokenIssuer.SESSION_LIFETIME));
		events.write(SecurityEventType.SIGNED_IN, userId, sessionId, device, now);
		return tokens.issue(userId, sessionId, accepted, refreshToken, now);
	}

	/**
	 * Continuing with Google accepts the notice that the app showed. If it changed meanwhile, the login
	 * goes on with the version that the user had accepted before, if any, and the API asks for the new one.
	 */
	private String acceptedNotice(UsedLoginCode used, Instant now) {
		if (notice.isCurrent(used.privacyNoticeVersion())) {
			users.acceptPrivacyNotice(used.userId(), used.privacyNoticeVersion(), now);
			return used.privacyNoticeVersion();
		}
		return users.findProfile(used.userId()).orElseThrow().privacyNoticeVersion();
	}

}
