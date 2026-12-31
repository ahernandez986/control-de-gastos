package io.github.ahernandez986.gastos.ingestion.adapter;

import java.time.Duration;

import io.github.ahernandez986.gastos.auth.CaptureTokens;
import io.github.ahernandez986.gastos.ingestion.application.DailyLimitException;
import io.github.ahernandez986.gastos.ingestion.application.ReceiveNotification;
import io.github.ahernandez986.gastos.ingestion.application.ReceiveNotification.Result;
import io.github.ahernandez986.gastos.ingestion.domain.NotificationText;
import io.github.ahernandez986.gastos.ingestion.domain.Source;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** What Shortcuts sends. A filter of auth has already checked the format and the attempts of the token. */
@RestController
class IngestionController {

	private final ReceiveNotification notifications;

	IngestionController(ReceiveNotification notifications) {
		this.notifications = notifications;
	}

	record NotificationRequest(Source source, String body) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "NotificationRequest";
		}

	}

	record NotificationResult(Result result) {
	}

	@PostMapping("/api/v1/ingestions")
	NotificationResult receive(@RequestAttribute(CaptureTokens.REQUEST_ATTRIBUTE) String token,
			@RequestBody NotificationRequest request) {
		if (request.source() == null) {
			throw new ErrorResponseException(HttpStatus.BAD_REQUEST);
		}
		return notifications.receive(token, request.source(), text(request.body()))
			.map(NotificationResult::new)
			.orElseThrow(IngestionController::unauthorized);
	}

	private static NotificationText text(String body) {
		try {
			return new NotificationText(body);
		}
		catch (IllegalArgumentException ex) {
			throw new ErrorResponseException(HttpStatus.BAD_REQUEST);
		}
	}

	private static ErrorResponseException unauthorized() {
		ErrorResponseException unauthorized = new ErrorResponseException(HttpStatus.UNAUTHORIZED);
		unauthorized.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
		return unauthorized;
	}

	@ExceptionHandler
	ErrorResponseException tooManyToday(DailyLimitException ex) {
		ErrorResponseException rejection = new ErrorResponseException(HttpStatus.TOO_MANY_REQUESTS);
		Duration wait = ex.retryAfter();
		rejection.getHeaders().set(HttpHeaders.RETRY_AFTER, String.valueOf(wait.toSeconds() + 1));
		return rejection;
	}

}
