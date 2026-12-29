package io.github.ahernandez986.gastos.auth.application;

import java.util.regex.Pattern;

/** How a token that is not a JWT looks: the prefix of the application, a mark of its kind and 256 random bits. */
abstract sealed class PrefixedTokenFormat permits RefreshTokenFormat, CaptureTokenFormat {

	private static final Pattern PREFIX = Pattern.compile("[a-z][a-z0-9]{1,9}");

	private final String start;

	private final Pattern token;

	PrefixedTokenFormat(String prefix, String mark) {
		if (!PREFIX.matcher(prefix).matches()) {
			throw new IllegalStateException(
					"auth.tokens.refresh-prefix must have 2 to 10 lowercase letters or digits, starting with a letter");
		}
		this.start = prefix + mark;
		this.token = Pattern.compile(start + "[A-Za-z0-9_-]{43}");
	}

	String withRandom(String random) {
		return start + random;
	}

	/** Lets a malformed token be rejected without asking the database. */
	public boolean matches(String value) {
		return value != null && token.matcher(value).matches();
	}

}
