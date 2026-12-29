package io.github.ahernandez986.gastos.auth.application;

/**
 * How a refresh token looks. The contract, the app and the gitleaks rule repeat the prefix, and a test
 * compares them. With another prefix no open session can be renewed, but none is revoked: it is not a
 * way to close them.
 */
public final class RefreshTokenFormat extends PrefixedTokenFormat {

	public RefreshTokenFormat(String prefix) {
		super(prefix, "_rt_");
	}

}
