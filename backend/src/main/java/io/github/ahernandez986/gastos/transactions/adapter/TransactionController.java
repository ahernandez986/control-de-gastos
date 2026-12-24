package io.github.ahernandez986.gastos.transactions.adapter;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.UUID;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.ahernandez986.gastos.transactions.application.AccountNotFoundException;
import io.github.ahernandez986.gastos.transactions.application.PurchaseConflictException;
import io.github.ahernandez986.gastos.transactions.application.RecordPurchase;
import io.github.ahernandez986.gastos.transactions.application.RecordPurchase.Recorded;
import io.github.ahernandez986.gastos.transactions.domain.Category;
import io.github.ahernandez986.gastos.transactions.domain.InvalidPurchaseException;
import io.github.ahernandez986.gastos.transactions.domain.Merchant;
import io.github.ahernandez986.gastos.transactions.domain.Purchase;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The user and the session always come from the access token, never from the request. */
@RestController
@RequestMapping("/api/v1/transactions")
class TransactionController {

	private static final Pattern AMOUNT = Pattern.compile("(0|[1-9][0-9]{0,6})\\.[0-9]{2}");

	private final RecordPurchase purchases;

	TransactionController(RecordPurchase purchases) {
		this.purchases = purchases;
	}

	record TransactionRequest(UUID requestId, UUID accountId, UUID cardId, String amount, String merchant,
			LocalDate date, Category category) {

		Purchase toDomain() {
			if (requestId == null || amount == null || !AMOUNT.matcher(amount).matches()) {
				throw new InvalidPurchaseException(InvalidPurchaseException.Reason.INVALID_DATA);
			}
			return new Purchase(accountId, cardId, new BigDecimal(amount), new Merchant(merchant), date, category);
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "TransactionRequest";
		}

	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Transaction(UUID id, UUID accountId, UUID cardId, String amount, String merchant, LocalDate date,
			Category category, int periodNumber) {

		static Transaction of(Recorded recorded) {
			Purchase purchase = recorded.transaction().purchase();
			return new Transaction(recorded.transaction().id(), purchase.accountId(), purchase.cardId(),
					purchase.amount().toPlainString(), purchase.merchant().value(), purchase.date(), purchase.category(),
					recorded.periodNumber());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Transaction";
		}

	}

	@PostMapping
	ResponseEntity<Transaction> create(@AuthenticationPrincipal Jwt token, @RequestBody TransactionRequest body) {
		Recorded recorded = purchases.add(UUID.fromString(token.getSubject()),
				UUID.fromString(token.getClaimAsString("sid")), body.requestId(), body.toDomain());
		return ResponseEntity.status(recorded.created() ? HttpStatus.CREATED : HttpStatus.OK)
			.body(Transaction.of(recorded));
	}

	@ExceptionHandler
	ErrorResponseException unknown(AccountNotFoundException ex) {
		return problem(HttpStatus.NOT_FOUND, null);
	}

	@ExceptionHandler
	ErrorResponseException rejected(InvalidPurchaseException ex) {
		return problem(HttpStatus.BAD_REQUEST, switch (ex.reason()) {
			case INVALID_DATA -> null;
			case MERCHANT_NOT_ALLOWED -> "/problems/merchant-not-allowed";
		});
	}

	@ExceptionHandler
	ErrorResponseException conflicting(PurchaseConflictException ex) {
		return problem(HttpStatus.CONFLICT, switch (ex.reason()) {
			case ALREADY_CREATED -> "/problems/transaction-already-created";
			case DATE_OUT_OF_RANGE -> "/problems/transaction-date-out-of-range";
			case ACCOUNT_ARCHIVED -> "/problems/account-archived";
			case DAILY_LIMIT_REACHED -> "/problems/daily-limit-reached";
		});
	}

	private static ErrorResponseException problem(HttpStatus status, String type) {
		ProblemDetail problem = ProblemDetail.forStatus(status);
		if (type != null) {
			problem.setType(URI.create(type));
		}
		return new ErrorResponseException(status, problem, null);
	}

}
