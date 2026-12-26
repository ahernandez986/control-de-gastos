package io.github.ahernandez986.gastos.auth;

import java.time.Instant;
import java.util.UUID;

/** What a new demo user starts with. This module, which depends on no other, does not know what it is. */
public interface DemoData {

	/** Runs in the transaction that creates the user, so if it fails there is no demo. */
	void fill(UUID userId, Instant now);

}
