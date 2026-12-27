package io.github.ahernandez986.gastos.transactions.adapter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.ahernandez986.gastos.cards.AccountOutlook;
import io.github.ahernandez986.gastos.transactions.adapter.TransactionController.Transaction;
import io.github.ahernandez986.gastos.transactions.application.AccountNotFoundException;
import io.github.ahernandez986.gastos.transactions.application.AccountSummaries;
import io.github.ahernandez986.gastos.transactions.application.AccountSummaries.Summary;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Listing;
import io.github.ahernandez986.gastos.transactions.domain.Category;
import io.github.ahernandez986.gastos.transactions.domain.LimitUse;
import io.github.ahernandez986.gastos.transactions.domain.PeriodSpending;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import static io.github.ahernandez986.gastos.transactions.adapter.TransactionController.problem;
import static io.github.ahernandez986.gastos.transactions.adapter.TransactionController.sessionId;
import static io.github.ahernandez986.gastos.transactions.adapter.TransactionController.userId;

/**
 * Under the path of the accounts, but in this module, because it adds up transactions. The user and the
 * session always come from the access token, never from the request.
 */
@RestController
class SummaryController {

	private final AccountSummaries summaries;

	SummaryController(AccountSummaries summaries) {
		this.summaries = summaries;
	}

	record Period(int number, LocalDate start, LocalDate cutoff, LocalDate paymentDue, boolean confirmed,
			boolean partial, boolean calendarKnown) {

		static Period of(AccountOutlook.Period period) {
			return new Period(period.number(), period.start(), period.cutoff(), period.paymentDue(),
					period.confirmed(), period.partial(), period.calendarKnown());
		}

	}

	record Limit(String amount, long percent, String difference, LimitUse.State state) {

		static Limit of(LimitUse use) {
			return use == null ? null : new Limit(use.limit().toPlainString(), use.percent(),
					use.difference().toPlainString(), use.state());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Limit";
		}

	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record CardSpending(UUID cardId, String spent) {

		static CardSpending of(PeriodSpending.OfCard card) {
			return new CardSpending(card.cardId(), card.spent().toPlainString());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "CardSpending";
		}

	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record CategorySpending(Category category, String spent, int percent) {

		static CategorySpending of(PeriodSpending.OfCategory category) {
			return new CategorySpending(category.category(), category.spent().toPlainString(), category.percent());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "CategorySpending";
		}

	}

	record NearCutoff(int count, List<Transaction> transactions) {

		static NearCutoff of(Listing listing, int period, Map<UUID, BigDecimal> counted) {
			return new NearCutoff(listing.count(),
					listing.newest().stream().map(stored -> Transaction.of(stored, period, counted)).toList());
		}

	}

	record InstallmentTotals(String spent, String pending, int active) {

		static InstallmentTotals of(AccountSummaries.Installments installments) {
			return installments.active() == 0 ? null
					: new InstallmentTotals(installments.spent().toPlainString(), installments.pending().toPlainString(),
							installments.active());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "InstallmentTotals";
		}

	}

	record PendingPayment(Period period, String spent, long daysToPayment) {

		static PendingPayment of(AccountSummaries.Pending pending, LocalDate today) {
			return new PendingPayment(Period.of(pending.period()), pending.spent().toPlainString(),
					ChronoUnit.DAYS.between(today, pending.period().paymentDue()));
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "PendingPayment";
		}

	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record AccountSummary(LocalDate today, long daysToCutoff, Period period, String spent, Limit limit,
			List<CardSpending> byCard, List<CategorySpending> topCategories, List<Transaction> latest,
			NearCutoff nearCutoff, List<PendingPayment> pendingPayments, InstallmentTotals installments) {

		static AccountSummary of(Summary summary) {
			LocalDate today = summary.today();
			int number = summary.period().number();
			return new AccountSummary(today, ChronoUnit.DAYS.between(today, summary.period().cutoff()),
					Period.of(summary.period()), summary.spending().total().toPlainString(), Limit.of(summary.limit()),
					summary.spending().byCard().stream().map(CardSpending::of).toList(),
					summary.spending().topCategories().stream().map(CategorySpending::of).toList(),
					summary.latest().stream().map(stored -> Transaction.of(stored, number, summary.counted())).toList(),
					NearCutoff.of(summary.nearCutoff(), number, summary.counted()),
					summary.pending().stream().map(pending -> PendingPayment.of(pending, today)).toList(),
					InstallmentTotals.of(summary.installments()));
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "AccountSummary";
		}

	}

	@GetMapping("/api/v1/credit-accounts/{accountId}/summary")
	AccountSummary summary(@AuthenticationPrincipal Jwt token, @PathVariable UUID accountId) {
		return AccountSummary.of(summaries.of(userId(token), sessionId(token), accountId));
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

}
