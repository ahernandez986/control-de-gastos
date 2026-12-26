package io.github.ahernandez986.gastos.transactions.adapter;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.github.ahernandez986.gastos.cards.CutoffRejectedException;
import io.github.ahernandez986.gastos.transactions.adapter.TransactionController.Period;
import io.github.ahernandez986.gastos.transactions.adapter.TransactionController.Transaction;
import io.github.ahernandez986.gastos.transactions.application.AccountNotFoundException;
import io.github.ahernandez986.gastos.transactions.application.CutoffChanges;
import io.github.ahernandez986.gastos.transactions.application.CutoffChanges.Result;
import io.github.ahernandez986.gastos.transactions.application.CutoffChanges.Target;
import io.github.ahernandez986.gastos.transactions.application.TransactionConflictException;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Relocated;
import io.github.ahernandez986.gastos.transactions.domain.InvalidMovementException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import static io.github.ahernandez986.gastos.transactions.adapter.TransactionController.problem;
import static io.github.ahernandez986.gastos.transactions.adapter.TransactionController.require;
import static io.github.ahernandez986.gastos.transactions.adapter.TransactionController.sessionId;
import static io.github.ahernandez986.gastos.transactions.adapter.TransactionController.userId;

/**
 * Under the path of the accounts, but in this module, because it answers with transactions. The user and the
 * session always come from the access token, never from the request.
 */
@RestController
@RequestMapping("/api/v1/credit-accounts/{accountId}/periods/{period}/cutoff")
class CutoffController {

	private final CutoffChanges changes;

	CutoffController(CutoffChanges changes) {
		this.changes = changes;
	}

	record CutoffRequest(Integer version, LocalDate cutoff) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "CutoffRequest";
		}

	}

	record RelocatedTransaction(Transaction transaction, int previousPeriodNumber) {

		static RelocatedTransaction of(Relocated relocated) {
			return new RelocatedTransaction(Transaction.of(relocated.transaction(), relocated.toPeriod()),
					relocated.fromPeriod());
		}

	}

	record CutoffChange(Period period, int changedCount, List<RelocatedTransaction> changed,
			List<Transaction> movedByHand) {

		static CutoffChange of(Result result) {
			return new CutoffChange(Period.of(result.period()), result.relocated().count(),
					result.relocated().newest().stream().map(RelocatedTransaction::of).toList(),
					result.movedByHand().stream().map(stored -> Transaction.of(stored, stored.movedToPeriod())).toList());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "CutoffChange";
		}

	}

	@PutMapping
	CutoffChange confirm(@AuthenticationPrincipal Jwt token, @PathVariable UUID accountId, @PathVariable int period,
			@RequestBody CutoffRequest body) {
		require(body.version() != null && body.cutoff() != null);
		return CutoffChange.of(changes
			.change(new Target(userId(token), sessionId(token), accountId, period, body.version()), body.cutoff()));
	}

	@DeleteMapping
	CutoffChange remove(@AuthenticationPrincipal Jwt token, @PathVariable UUID accountId, @PathVariable int period,
			@RequestParam int version) {
		return CutoffChange
			.of(changes.change(new Target(userId(token), sessionId(token), accountId, period, version), null));
	}

	@ExceptionHandler
	ErrorResponseException unknown(AccountNotFoundException ex) {
		return problem(HttpStatus.NOT_FOUND, null);
	}

	/** Spring would repeat the value of the parameter. */
	@ExceptionHandler
	ErrorResponseException unreadable(MethodArgumentTypeMismatchException ex) {
		return problem(HttpStatus.BAD_REQUEST, null);
	}

	@ExceptionHandler
	ErrorResponseException rejected(InvalidMovementException ex) {
		return problem(HttpStatus.BAD_REQUEST, null);
	}

	@ExceptionHandler
	ErrorResponseException rejected(CutoffRejectedException ex) {
		return problem(HttpStatus.CONFLICT, switch (ex.reason()) {
			case ACCOUNT_CHANGED -> "/problems/account-changed";
			case PERIOD_OPEN -> "/problems/period-open";
			case OUT_OF_RANGE -> "/problems/cutoff-out-of-range";
		});
	}

	@ExceptionHandler
	ErrorResponseException conflicting(TransactionConflictException ex) {
		return TransactionController.conflict(ex);
	}

}
