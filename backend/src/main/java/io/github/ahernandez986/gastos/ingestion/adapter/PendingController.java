package io.github.ahernandez986.gastos.ingestion.adapter;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.ahernandez986.gastos.ingestion.application.PendingNotifications;
import io.github.ahernandez986.gastos.ingestion.application.PendingNotifications.Pending;
import io.github.ahernandez986.gastos.ingestion.application.PendingNotifications.Review;
import io.github.ahernandez986.gastos.ingestion.application.PendingNotifications.Target;
import io.github.ahernandez986.gastos.ingestion.domain.PendingNotification;
import io.github.ahernandez986.gastos.ingestion.domain.PurchaseNotice.Type;
import io.github.ahernandez986.gastos.ingestion.domain.Reason;
import io.github.ahernandez986.gastos.ingestion.domain.Source;
import io.github.ahernandez986.gastos.transactions.CompletedMovements.CompletedMovement;
import io.github.ahernandez986.gastos.transactions.CompletedMovements.Rejection;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * What waits for the person, for the app. The user and the session always come from the access token, and the
 * capture token opens neither route.
 */
@RestController
@RequestMapping("/api/v1/ingestions")
class PendingController {

	private static final ZoneId ZONE = ZoneId.of("America/Mexico_City");

	private static final Pattern AMOUNT = Pattern.compile("(0|[1-9][0-9]{0,6})\\.[0-9]{2}");

	private static final String ALREADY_REVIEWED = "/problems/notification-already-reviewed";

	private final PendingNotifications notifications;

	PendingController(PendingNotifications notifications) {
		this.notifications = notifications;
	}

	/** The type of movement that the contract proposes to complete it. */
	enum CompletedAs {

		PURCHASE, REFUND

	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record PendingItem(UUID id, Source source, CompletedAs type, Reason reason, String ending, String merchant, String amount,
			Instant operatedAt, String text, Instant receivedAt) {

		static PendingItem of(PendingNotification pending) {
			return new PendingItem(pending.id(), pending.source(),
					pending.type() == Type.CANCELLATION ? CompletedAs.REFUND : CompletedAs.PURCHASE, pending.reason(), pending.ending(),
					pending.merchant(), pending.amount() == null ? null : pending.amount().toPlainString(),
					pending.operatedAt() == null ? null : pending.operatedAt().atZone(ZONE).toInstant(), pending.text(),
					pending.receivedAt());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "PendingItem";
		}

	}

	record PendingList(int count, int withoutAmount, String knownAmount, List<PendingItem> notifications) {

		static PendingList of(Pending pending) {
			return new PendingList(pending.count(), pending.withoutAmount(), pending.knownAmount().toPlainString(),
					pending.latest().stream().map(PendingItem::of).toList());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "PendingList";
		}

	}

	enum Action {

		COMPLETE, DISCARD

	}

	record MovementRequest(String type, UUID accountId, UUID cardId, String amount, String merchant, LocalDate date,
			String category) {

		CompletedMovement toCompleted() {
			if (amount == null || !AMOUNT.matcher(amount).matches()) {
				throw problem(HttpStatus.BAD_REQUEST, null);
			}
			return new CompletedMovement(type, accountId, cardId, date, new BigDecimal(amount), merchant, category);
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "MovementRequest";
		}

	}

	/** @param transaction only to complete it */
	record ReviewRequest(Action action, MovementRequest transaction) {
	}

	@GetMapping
	PendingList list(@AuthenticationPrincipal Jwt token) {
		return PendingList.of(notifications.list(userId(token), sessionId(token)));
	}

	@PostMapping("/{ingestionId}/review")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void review(@AuthenticationPrincipal Jwt token, @PathVariable UUID ingestionId, @RequestBody ReviewRequest body) {
		// Nobody should lose what they wrote because of a wrong action.
		if (body.action() == null || (body.action() == Action.COMPLETE) != (body.transaction() != null)) {
			throw problem(HttpStatus.BAD_REQUEST, null);
		}
		Target target = new Target(userId(token), sessionId(token), ingestionId);
		Review review = body.action() == Action.DISCARD ? notifications.discard(target)
				: notifications.complete(target, body.transaction().toCompleted());
		switch (review.result()) {
			case DONE -> {
				// Nothing to say: the app loads the list again.
			}
			case UNKNOWN -> throw problem(HttpStatus.NOT_FOUND, null);
			case ALREADY_REVIEWED -> throw problem(HttpStatus.CONFLICT, ALREADY_REVIEWED);
			case REJECTED -> throw rejected(review.rejection());
		}
	}

	/** The same answers as a movement recorded by hand. */
	private static ErrorResponseException rejected(Rejection rejection) {
		return switch (rejection) {
			case INVALID_DATA -> problem(HttpStatus.BAD_REQUEST, null);
			case MERCHANT_NOT_ALLOWED -> problem(HttpStatus.BAD_REQUEST, "/problems/merchant-not-allowed");
			case UNKNOWN_ACCOUNT -> problem(HttpStatus.NOT_FOUND, null);
			case DATE_OUT_OF_RANGE -> problem(HttpStatus.CONFLICT, "/problems/transaction-date-out-of-range");
			case ACCOUNT_ARCHIVED -> problem(HttpStatus.CONFLICT, "/problems/account-archived");
			case DAILY_LIMIT_REACHED -> problem(HttpStatus.CONFLICT, "/problems/daily-limit-reached");
			case DEMO_LIMIT_REACHED -> problem(HttpStatus.CONFLICT, "/problems/demo-limit-reached");
			case ALREADY_RECORDED -> problem(HttpStatus.CONFLICT, ALREADY_REVIEWED);
		};
	}

	private static UUID userId(Jwt token) {
		return UUID.fromString(token.getSubject());
	}

	private static UUID sessionId(Jwt token) {
		return UUID.fromString(token.getClaimAsString("sid"));
	}

	/** Spring would repeat the value of the parameter. */
	@ExceptionHandler
	ErrorResponseException unreadable(MethodArgumentTypeMismatchException ex) {
		return problem(HttpStatus.BAD_REQUEST, null);
	}

	private static ErrorResponseException problem(HttpStatus status, String type) {
		ProblemDetail problem = ProblemDetail.forStatus(status);
		if (type != null) {
			problem.setType(URI.create(type));
		}
		return new ErrorResponseException(status, problem, null);
	}

}
