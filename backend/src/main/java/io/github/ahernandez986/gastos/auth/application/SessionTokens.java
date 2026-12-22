package io.github.ahernandez986.gastos.auth.application;

import java.time.Duration;

/** The only moment when the refresh token exists outside the phone. */
public record SessionTokens(String accessToken, Duration accessTokenLifetime, String refreshToken) {

	/** Records print their fields, and these are secrets. */
	@Override
	public String toString() {
		return "SessionTokens";
	}

}
