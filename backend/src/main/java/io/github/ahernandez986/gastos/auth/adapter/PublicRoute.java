package io.github.ahernandez986.gastos.auth.adapter;

import java.time.Duration;

/**
 * Attempts allowed during a period on the routes that need no access token. The owner approved the
 * numbers (docs/adr/0007-limites-en-memoria.md).
 */
enum PublicRoute {

	LOGIN_START(10, 60),

	LOGIN_EXCHANGE(10, 60),

	/** Apart from the login, so that neither can use up the attempts of the other. */
	REAUTHENTICATION_START(10, 60),

	/** The app refreshes every 15 minutes, and people on one network share the address. */
	REFRESH(30, 120),

	/** Each one creates a user, so an address gets its places back together, after the whole hour. */
	DEMO(3, 20, Duration.ofHours(1), true);

	final int perAddress;

	final int global;

	final Duration period;

	/** Whether an address recovers all its attempts at once, and not little by little. */
	final boolean addressRecoversTogether;

	PublicRoute(int perAddress, int global) {
		this(perAddress, global, Duration.ofMinutes(10), false);
	}

	PublicRoute(int perAddress, int global, Duration period, boolean addressRecoversTogether) {
		this.perAddress = perAddress;
		this.global = global;
		this.period = period;
		this.addressRecoversTogether = addressRecoversTogether;
	}

}
