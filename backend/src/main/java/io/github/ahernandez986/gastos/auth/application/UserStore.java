package io.github.ahernandez986.gastos.auth.application;

import java.time.Instant;
import java.util.UUID;

public interface UserStore {

	/** The user with this Google sub, created if it is the first login. */
	UUID findOrCreate(GoogleAccount account, Instant now);

}
