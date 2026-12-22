package io.github.ahernandez986.gastos.auth.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class GoogleLoginSettingsTests {

	private static final String CALLBACK = "https://api.example.com/api/v1/auth/google/callback";

	private static final String APP = "exp://192.0.2.10:8081/--/auth";

	@Test
	void withoutVariablesTheLoginIsOff() {
		assertThat(GoogleLogin.parse("", " ", "", "").enabled()).isFalse();
	}

	@ParameterizedTest
	@CsvSource({ "'', private-text, " + CALLBACK + ", " + APP, "id, '', " + CALLBACK + ", " + APP,
			"id, private-text, '', " + APP, "id, private-text, " + CALLBACK + ", ''" })
	void aPartialConfigurationDoesNotStart(String id, String secret, String callback, String app) {
		assertThatIllegalStateException().isThrownBy(() -> GoogleLogin.parse(id, secret, callback, app))
			.withMessageContaining("AUTH_GOOGLE_CLIENT_ID")
			.withMessageNotContaining("private-text");
	}

	@ParameterizedTest
	@ValueSource(strings = { "http://api.example.com/api/v1/auth/google/callback", "https://api.example.com/other",
			CALLBACK + "?x=1", "https://user@api.example.com/api/v1/auth/google/callback", "not an address" })
	void theCallbackMustBeOurs(String callback) {
		assertThatIllegalStateException().isThrownBy(() -> GoogleLogin.parse("id", "secret", callback, APP))
			.withMessageContaining("AUTH_GOOGLE_CALLBACK_URI");
	}

	@ParameterizedTest
	@ValueSource(strings = { APP + ",", APP + "?x=1", APP + "#x", "192.0.2.10:8081", "not an address" })
	void theAddressesOfTheAppMustBeComplete(String app) {
		assertThatIllegalStateException().isThrownBy(() -> GoogleLogin.parse("id", "secret", CALLBACK, app))
			.withMessageContaining("AUTH_APP_REDIRECT_URIS");
	}

	@Test
	void theAddressesOfGoogleAreTheOnesItPublishes() {
		var google = GoogleLogin.parse("id", "secret", CALLBACK, APP).client().getProviderDetails();

		assertThat(google.getIssuerUri()).isEqualTo("https://accounts.google.com");
		assertThat(google.getAuthorizationUri()).isEqualTo("https://accounts.google.com/o/oauth2/v2/auth");
		assertThat(google.getTokenUri()).isEqualTo("https://oauth2.googleapis.com/token");
		assertThat(google.getJwkSetUri()).isEqualTo("https://www.googleapis.com/oauth2/v3/certs");
		assertThat(google.getUserInfoEndpoint().getUri()).isNull();
	}

	@Test
	void theSecretIsNotPrinted() {
		GoogleLogin login = GoogleLogin.parse("id", "private-text", CALLBACK, APP + " , exp://192.0.2.11:8081");

		assertThat(login.appRedirectUris()).containsExactlyInAnyOrder(APP, "exp://192.0.2.11:8081");
		assertThat(login).hasToString("GoogleLogin[enabled=true]");
	}

}
