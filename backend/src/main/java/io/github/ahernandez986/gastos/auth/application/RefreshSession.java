package io.github.ahernandez986.gastos.auth.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import io.github.ahernandez986.gastos.auth.application.SessionStore.StoredRefreshToken;
import io.github.ahernandez986.gastos.auth.domain.RevocationReason;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Trades a refresh token, which stops working, for new tokens of the same session. */
@Service
public class RefreshSession {

	private final SessionStore sessions;

	private final SessionRevoker revoker;

	private final AuthorizedEmails authorizedEmails;

	private final RefreshLimit limit;

	private final SessionTokenIssuer tokens;

	private final Secrets secrets;

	private final Clock clock;

	RefreshSession(SessionStore sessions, SessionRevoker revoker, AuthorizedEmails authorizedEmails,
			RefreshLimit limit, SessionTokenIssuer tokens, Secrets secrets, Clock clock) {
		this.sessions = sessions;
		this.revoker = revoker;
		this.authorizedEmails = authorizedEmails;
		this.limit = limit;
		this.tokens = tokens;
		this.secrets = secrets;
		this.clock = clock;
	}

	/**
	 * Empty if the token does not work. It does not throw, because that would undo the revocation.
	 * <p>
	 * Of two simultaneous refreshes the second one waits, finds its token rotated and revokes the
	 * session, because nobody can tell which of the two is the thief (docs/adr/0004).
	 * @throws TooManyAttemptsException if the session refreshed too often. The token still works.
	 */
	@Transactional
	public Optional<SessionTokens> refresh(String refreshToken) {
		return sessions.lockByRefreshToken(secrets.hash(refreshToken))
			.filter(stored -> !stored.sessionRevoked())
			.flatMap(this::renew);
	}

	private Optional<SessionTokens> renew(StoredRefreshToken stored) {
		// Before the expiry: a reused token gives the thief away even if it already expired.
		if (stored.rotated()) {
			revoker.revoke(stored.userId(), stored.sessionId(), RevocationReason.REFRESH_REUSE);
			return Optional.empty();
		}
		Instant now = clock.instant();
		if (!now.isBefore(stored.expiresAt())) {
			return Optional.empty();
		}
		if (!authorizedEmails.include(stored.email())) {
			revoker.revoke(stored.userId(), stored.sessionId(), RevocationReason.EMAIL_REMOVED);
			return Optional.empty();
		}
		// Last, so that a session over the limit is still revoked. Nothing has changed yet.
		limit.count(stored.sessionId());
		String refreshToken = tokens.newRefreshToken();
		sessions.rotate(stored.userId(), stored.sessionId(), secrets.hash(refreshToken), now,
				now.plus(SessionTokenIssuer.SESSION_LIFETIME));
		return Optional
			.of(tokens.issue(stored.userId(), stored.sessionId(), stored.privacyNoticeVersion(), refreshToken, now));
	}

}
