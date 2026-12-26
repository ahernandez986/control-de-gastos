package io.github.ahernandez986.gastos.auth;

import java.util.UUID;

/**
 * Whether the user of an access token can still use their data. The token alone is not enough: after a
 * restart, one of a closed session or of a deleted user works until it expires (docs/adr/0008).
 * Whoever is no longer in answers 401 by itself.
 */
public interface CurrentSessions {

	/** For reading. */
	void requireOpen(UUID userId, UUID sessionId);

	/**
	 * For writing, always before any other lock. Until the transaction ends the user cannot be deleted,
	 * so no row is left without its user, and their other writes wait (docs/adr/0011).
	 */
	void requireOpenAndLockUser(UUID userId, UUID sessionId);

	/** Whether the user is a temporary one. The caller has already checked the session. */
	boolean isDemo(UUID userId);

}
