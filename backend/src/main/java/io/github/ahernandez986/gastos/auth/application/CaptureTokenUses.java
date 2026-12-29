package io.github.ahernandez986.gastos.auth.application;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.CaptureTokens;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class CaptureTokenUses implements CaptureTokens {

	private final CaptureTokenStore tokens;

	private final CaptureTokenFormat format;

	private final UserStore users;

	private final AuthorizedEmails authorizedEmails;

	private final Secrets secrets;

	private final Clock clock;

	CaptureTokenUses(CaptureTokenStore tokens, CaptureTokenFormat format, UserStore users,
			AuthorizedEmails authorizedEmails, Secrets secrets, Clock clock) {
		this.tokens = tokens;
		this.format = format;
		this.users = users;
		this.authorizedEmails = authorizedEmails;
		this.secrets = secrets;
		this.clock = clock;
	}

	/**
	 * Mandatory, because a lock that ends before the write protects nothing. An email outside the list
	 * keeps its token, which works again if the owner authorizes it again.
	 */
	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public Optional<UUID> useAndLockUser(String token) {
		if (!format.matches(token)) {
			return Optional.empty();
		}
		byte[] hash = secrets.hash(token);
		return tokens.findUser(hash).filter(userId -> {
			users.lock(userId);
			// After the lock, so both see a deletion, a revocation or a new token that has just finished.
			return isAuthorized(userId) && tokens.recordUse(userId, hash, clock.instant());
		});
	}

	private boolean isAuthorized(UUID userId) {
		return users.findProfile(userId).filter(user -> !user.demo() && authorizedEmails.include(user.email())).isPresent();
	}

}
