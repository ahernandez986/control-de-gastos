package io.github.ahernandez986.gastos.auth.application;

/** How the token of Shortcuts looks. Its mark keeps it apart from a refresh token. */
public final class CaptureTokenFormat extends PrefixedTokenFormat {

	public CaptureTokenFormat(String prefix) {
		super(prefix, "_ing_");
	}

}
