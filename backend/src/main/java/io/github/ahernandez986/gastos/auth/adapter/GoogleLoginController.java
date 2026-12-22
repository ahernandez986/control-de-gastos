package io.github.ahernandez986.gastos.auth.adapter;

import java.net.URI;
import java.time.Duration;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Sends the browser to Google. GoogleLoginConfiguration receives it when it returns. */
@RestController
class GoogleLoginController {

	private static final Pattern STATE = Pattern.compile("[A-Za-z0-9_-]{43,128}");

	private static final Pattern CODE_CHALLENGE = Pattern.compile("[A-Za-z0-9_-]{43}");

	private static final Pattern PRIVACY_NOTICE_VERSION = Pattern.compile("[A-Za-z0-9._-]{1,20}");

	/** Only a new deployment turns the login on. */
	private static final Duration RETRY_AFTER = Duration.ofHours(1);

	private final GoogleLogin google;

	private final PendingLoginRepository pendingLogins;

	private final AttemptLimits limits;

	private final DefaultOAuth2AuthorizationRequestResolver requests;

	GoogleLoginController(GoogleLogin google, PendingLoginRepository pendingLogins, AttemptLimits limits) {
		this.google = google;
		this.pendingLogins = pendingLogins;
		this.limits = limits;
		this.requests = google.enabled() ? requests(google) : null;
	}

	@GetMapping(GoogleLogin.START_PATH)
	ResponseEntity<Void> start(@RequestParam("redirect_uri") String redirectUri, @RequestParam String state,
			@RequestParam("code_challenge") String codeChallenge,
			@RequestParam("code_challenge_method") String codeChallengeMethod,
			@RequestParam("privacy_notice_version") String privacyNoticeVersion, HttpServletRequest request,
			HttpServletResponse response) {
		if (!google.enabled()) {
			ErrorResponseException unavailable = new ErrorResponseException(HttpStatus.SERVICE_UNAVAILABLE);
			unavailable.getHeaders().set(HttpHeaders.RETRY_AFTER, String.valueOf(RETRY_AFTER.toSeconds()));
			throw unavailable;
		}
		if (!google.appRedirectUris().contains(redirectUri) || !STATE.matcher(state).matches()
				|| !CODE_CHALLENGE.matcher(codeChallenge).matches() || !"S256".equals(codeChallengeMethod)
				|| !PRIVACY_NOTICE_VERSION.matcher(privacyNoticeVersion).matches()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		}
		limits.count(PublicRoute.LOGIN_START, request);
		OAuth2AuthorizationRequest login = PendingLoginRepository.with(
				new PendingLogin(redirectUri, state, codeChallenge, privacyNoticeVersion),
				requests.resolve(request, GoogleLogin.REGISTRATION_ID));
		pendingLogins.saveAuthorizationRequest(login, request, response);
		return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(login.getAuthorizationRequestUri())).build();
	}

	/** Adds its own state, nonce and PKCE verifier to each login. */
	private static DefaultOAuth2AuthorizationRequestResolver requests(GoogleLogin google) {
		var resolver = new DefaultOAuth2AuthorizationRequestResolver(
				new InMemoryClientRegistrationRepository(google.client()));
		// Google would otherwise choose the only open account without asking.
		resolver.setAuthorizationRequestCustomizer(
				login -> login.additionalParameters(parameters -> parameters.put("prompt", "select_account")));
		return resolver;
	}

}
