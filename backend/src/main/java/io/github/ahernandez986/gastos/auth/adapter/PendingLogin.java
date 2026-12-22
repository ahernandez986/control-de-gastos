package io.github.ahernandez986.gastos.auth.adapter;

import java.io.Serializable;

/** What the app sent when it started the login, and waits for the browser to come back from Google. */
record PendingLogin(String redirectUri, String state, String codeChallenge,
		String privacyNoticeVersion) implements Serializable {

	/** Every value is safe in a URL: the address comes from a closed list, and the rest is base64url. */
	String success(String code) {
		return redirectUri + "?code=" + code + "&state=" + state;
	}

	String failure(LoginError error) {
		return redirectUri + "?error=" + error.value() + "&state=" + state;
	}

	/** The LoginError values of the contract. Task 2.8 adds the one for accounts that are not authorized. */
	enum LoginError {

		CANCELLED("cancelled"), FAILED("failed");

		private final String value;

		LoginError(String value) {
			this.value = value;
		}

		String value() {
			return value;
		}

	}

}
