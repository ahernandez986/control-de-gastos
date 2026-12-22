package io.github.ahernandez986.gastos.auth.adapter;

/**
 * Attempts allowed every ten minutes on the routes that need no access token. The owner approved the
 * numbers (docs/adr/0007-limites-en-memoria.md).
 */
enum PublicRoute {

	LOGIN_START(10, 60),

	LOGIN_EXCHANGE(10, 60),

	/** The app refreshes every 15 minutes, and people on one network share the address. */
	REFRESH(30, 120);

	final int perAddress;

	final int global;

	PublicRoute(int perAddress, int global) {
		this.perAddress = perAddress;
		this.global = global;
	}

}
