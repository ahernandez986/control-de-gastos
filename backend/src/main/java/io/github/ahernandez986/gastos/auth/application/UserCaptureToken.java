package io.github.ahernandez986.gastos.auth.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.application.CaptureTokenStore.StoredCaptureToken;
import io.github.ahernandez986.gastos.auth.domain.DeviceName;
import io.github.ahernandez986.gastos.auth.domain.SecurityEventType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The capture token of the authenticated user (docs/adr/0017-token-de-captura.md). Every change locks
 * first the session and then the user, in the same order as the deletion of the account.
 */
@Service
public class UserCaptureToken {

	private final CaptureTokenStore tokens;

	private final CaptureTokenFormat format;

	private final UserSessions sessions;

	private final UserStore users;

	private final Reauthentication reauthentication;

	private final SecurityEvents events;

	private final Secrets secrets;

	private final Clock clock;

	UserCaptureToken(CaptureTokenStore tokens, CaptureTokenFormat format, UserSessions sessions, UserStore users,
			Reauthentication reauthentication, SecurityEvents events, Secrets secrets, Clock clock) {
		this.tokens = tokens;
		this.format = format;
		this.sessions = sessions;
		this.users = users;
		this.reauthentication = reauthentication;
		this.events = events;
		this.secrets = secrets;
		this.clock = clock;
	}

	/** The only time that the token leaves the application. */
	public record CreatedCaptureToken(String value, DeviceName device, Instant createdAt) {

		/** Records print their fields, and the value is a secret. */
		@Override
		public String toString() {
			return "CreatedCaptureToken";
		}

	}

	/** @throws SessionClosedException if the current session is not open */
	@Transactional(readOnly = true)
	public Optional<StoredCaptureToken> find(UUID userId, UUID currentSessionId) {
		sessions.list(userId, currentSessionId);
		return tokens.find(userId);
	}

	/**
	 * Replaces the previous token, which stops working. Empty, without any change, if the permission
	 * does not work.
	 * @throws SessionClosedException if the current session is not open
	 */
	@Transactional
	public Optional<CreatedCaptureToken> create(UUID userId, UUID currentSessionId, String permission) {
		DeviceName device = sessions.lockCurrent(userId, currentSessionId);
		if (!reauthentication.usePermission(userId, currentSessionId, permission)) {
			return Optional.empty();
		}
		users.lock(userId);
		deleteCurrent(userId, currentSessionId, device);
		String value = format.withRandom(secrets.random());
		// After the event of the previous token, so that the list of events keeps the order.
		Instant now = clock.instant();
		tokens.save(userId, secrets.hash(value), device, now);
		events.write(SecurityEventType.CAPTURE_TOKEN_CREATED, userId, currentSessionId, device, now);
		return Optional.of(new CreatedCaptureToken(value, device, now));
	}

	/**
	 * Without a token it changes nothing.
	 * @throws SessionClosedException if the current session is not open
	 */
	@Transactional
	public void revoke(UUID userId, UUID currentSessionId) {
		DeviceName device = sessions.lockCurrent(userId, currentSessionId);
		users.lock(userId);
		deleteCurrent(userId, currentSessionId, device);
	}

	private void deleteCurrent(UUID userId, UUID sessionId, DeviceName device) {
		if (tokens.delete(userId)) {
			events.write(SecurityEventType.CAPTURE_TOKEN_REVOKED, userId, sessionId, device, clock.instant());
		}
	}

}
