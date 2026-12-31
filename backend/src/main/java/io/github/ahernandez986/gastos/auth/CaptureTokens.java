package io.github.ahernandez986.gastos.auth;

import java.util.Optional;
import java.util.UUID;

/**
 * The token that Shortcuts sends instead of a session. It only says whose notification arrived: it
 * opens no session and no other route accepts it (docs/adr/0017-token-de-captura.md).
 */
public interface CaptureTokens {

	/** Where the request keeps a token whose format and attempts were already checked. */
	String REQUEST_ATTRIBUTE = "captureToken";

	/**
	 * The user of the token, or empty if it does not work. It records the use and needs the transaction
	 * of the write, always before any other lock: until it ends the user cannot be deleted, so no row is
	 * left without its user (docs/adr/0011).
	 */
	Optional<UUID> useAndLockUser(String token);

}
