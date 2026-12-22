package io.github.ahernandez986.gastos.auth.application;

import java.time.Instant;
import java.util.UUID;

public interface UserStore {

	/**
	 * The user with this Google sub, created if it is the first login. The stored email becomes the one
	 * of this login, because each refresh compares it with the list of authorized emails.
	 */
	UUID findOrCreate(GoogleAccount account, Instant now);

}
