package io.github.ahernandez986.gastos.auth.adapter;

import java.util.regex.Pattern;

import io.github.ahernandez986.gastos.auth.adapter.LoginExchangeController.Tokens;
import io.github.ahernandez986.gastos.auth.application.RefreshSession;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Public, because the access token has usually expired when the app needs it. */
@RestController
class RefreshController {

	static final String PATH = "/api/v1/auth/refresh";

	private static final Pattern REFRESH_TOKEN = Pattern.compile("cdg_rt_[A-Za-z0-9_-]{43}");

	private final GoogleLogin google;

	private final RefreshSession refreshSession;

	private final AttemptLimits limits;

	RefreshController(GoogleLogin google, RefreshSession refreshSession, AttemptLimits limits) {
		this.google = google;
		this.refreshSession = refreshSession;
		this.limits = limits;
	}

	record RefreshRequest(String refreshToken) {

		/** Records print their fields, and this one is a secret. */
		@Override
		public String toString() {
			return "RefreshRequest";
		}

	}

	/** Every token that does not work gets the same answer, which does not say why. */
	@PostMapping(PATH)
	ResponseEntity<Tokens> refresh(@RequestBody RefreshRequest body, HttpServletRequest request) {
		if (body.refreshToken() == null || !REFRESH_TOKEN.matcher(body.refreshToken()).matches()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		}
		// With the login turned off nobody stays inside, and asking would keep the database awake.
		if (!google.enabled()) {
			throw SecurityConfiguration.unauthorized();
		}
		limits.count(PublicRoute.REFRESH, request);
		return refreshSession.refresh(body.refreshToken())
			.map(tokens -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Tokens.of(tokens)))
			.orElseThrow(SecurityConfiguration::unauthorized);
	}

}
