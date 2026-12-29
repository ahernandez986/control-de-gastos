package io.github.ahernandez986.gastos.auth.adapter;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.ahernandez986.gastos.auth.application.CaptureTokenStore.StoredCaptureToken;
import io.github.ahernandez986.gastos.auth.application.UserCaptureToken;
import io.github.ahernandez986.gastos.auth.application.UserCaptureToken.CreatedCaptureToken;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The token that Shortcuts uses, one per user. The user and the current session always come from the
 * access token, never from the request.
 */
@RestController
class CaptureTokenController {

	static final String PATH = "/api/v1/ingestion-tokens";

	private final UserCaptureToken captureToken;

	CaptureTokenController(UserCaptureToken captureToken) {
		this.captureToken = captureToken;
	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record CaptureTokenStatus(ActiveCaptureToken active) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	record ActiveCaptureToken(String deviceName, Instant createdAt, Instant lastUsedAt) {

		static ActiveCaptureToken of(StoredCaptureToken token) {
			return new ActiveCaptureToken(token.device().value(), token.createdAt(), token.lastUsedAt());
		}

	}

	record NewCaptureToken(String token, String deviceName, Instant createdAt) {

		static NewCaptureToken of(CreatedCaptureToken created) {
			return new NewCaptureToken(created.value(), created.device().value(), created.createdAt());
		}

		/** Records print their fields, and the token is a secret. */
		@Override
		public String toString() {
			return "NewCaptureToken";
		}

	}

	@GetMapping(PATH)
	CaptureTokenStatus status(@AuthenticationPrincipal Jwt token) {
		return new CaptureTokenStatus(
				captureToken.find(SessionController.userId(token), SessionController.sessionId(token))
					.map(ActiveCaptureToken::of)
					.orElse(null));
	}

	/** A missing permission gets the same answer as one that does not work. */
	@PostMapping(PATH)
	ResponseEntity<NewCaptureToken> create(@AuthenticationPrincipal Jwt token,
			@RequestHeader(name = ReauthenticationController.PERMISSION_HEADER, required = false) String permission) {
		ReauthenticationController.rejectDemo(token);
		if (!LoginExchangeController.isSecret(permission)) {
			throw ReauthenticationController.required();
		}
		return captureToken.create(SessionController.userId(token), SessionController.sessionId(token), permission)
			.map(created -> ResponseEntity.status(HttpStatus.CREATED)
				.cacheControl(CacheControl.noStore())
				.body(NewCaptureToken.of(created)))
			.orElseThrow(ReauthenticationController::required);
	}

	/** Needs no recent login: whoever suspects of the token must be able to stop it at once. */
	@DeleteMapping(PATH)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void revoke(@AuthenticationPrincipal Jwt token) {
		captureToken.revoke(SessionController.userId(token), SessionController.sessionId(token));
	}

}
