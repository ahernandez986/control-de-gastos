package io.github.ahernandez986.gastos.cards.adapter;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.ahernandez986.gastos.cards.application.AccountConflictException;
import io.github.ahernandez986.gastos.cards.application.CreditAccounts;
import io.github.ahernandez986.gastos.cards.application.CreditAccounts.Creation;
import io.github.ahernandez986.gastos.cards.application.CreditAccounts.Current;
import io.github.ahernandez986.gastos.cards.application.CreditAccounts.Preview;
import io.github.ahernandez986.gastos.cards.domain.Alias;
import io.github.ahernandez986.gastos.cards.domain.Bank;
import io.github.ahernandez986.gastos.cards.domain.CardType;
import io.github.ahernandez986.gastos.cards.domain.CreditAccount;
import io.github.ahernandez986.gastos.cards.domain.CutoffTerms;
import io.github.ahernandez986.gastos.cards.domain.InvalidAccountException;
import io.github.ahernandez986.gastos.cards.domain.InvalidAccountException.Reason;
import io.github.ahernandez986.gastos.cards.domain.NewAccount;
import io.github.ahernandez986.gastos.cards.domain.NewCard;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The user and the session always come from the access token, never from the request. */
@RestController
@RequestMapping("/api/v1/credit-accounts")
class CreditAccountController {

	/** Up to 10 digits before the point, as in the database. */
	private static final Pattern AMOUNT = Pattern.compile("(0|[1-9][0-9]{0,9})\\.[0-9]{2}");

	private final CreditAccounts accounts;

	CreditAccountController(CreditAccounts accounts) {
		this.accounts = accounts;
	}

	record AccountTerms(Bank bank, Integer cutoffDay, Integer paymentDays) {

		CutoffTerms toDomain() {
			if (bank == null || cutoffDay == null || paymentDays == null) {
				throw invalid();
			}
			try {
				return new CutoffTerms(cutoffDay, bank.cutoffType(), paymentDays);
			}
			catch (IllegalArgumentException ex) {
				throw invalid();
			}
		}

	}

	record CardRequest(String ending, CardType type, String alias) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "CardRequest";
		}

	}

	record AccountRequest(UUID requestId, Bank bank, String alias, String notificationEnding, Integer cutoffDay,
			Integer paymentDays, String spendingLimit, LocalDate startsOn, List<CardRequest> cards) {

		NewAccount toDomain() {
			if (requestId == null || cards == null || cards.contains(null)
					|| spendingLimit != null && !AMOUNT.matcher(spendingLimit).matches()) {
				throw invalid();
			}
			return new NewAccount(bank, new Alias(alias), notificationEnding,
					new AccountTerms(bank, cutoffDay, paymentDays).toDomain(),
					spendingLimit == null ? null : new BigDecimal(spendingLimit), startsOn,
					cards.stream()
						.map(card -> new NewCard(card.ending(), card.type(),
								card.alias() == null ? null : new Alias(card.alias())))
						.toList());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "AccountRequest";
		}

	}

	record AccountPreview(LocalDate today, LocalDate earliestStart, LocalDate cutoff, LocalDate paymentDue,
			boolean calendarKnown) {

		static AccountPreview of(Preview preview) {
			return new AccountPreview(preview.today(), preview.earliestStart(), preview.period().cutoff(),
					preview.period().paymentDue(), preview.period().calendarKnown());
		}

	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Card(UUID id, String ending, CardType type, String alias) {

		static Card of(CreditAccount.Card card) {
			return new Card(card.id(), card.ending(), card.type(), card.alias() == null ? null : card.alias().value());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Card";
		}

	}

	record Period(int number, LocalDate start, LocalDate cutoff, LocalDate paymentDue, boolean confirmed,
			boolean partial, boolean calendarKnown) {
	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Account(UUID id, Bank bank, String alias, String notificationEnding, int cutoffDay, int paymentDays,
			String spendingLimit, LocalDate startsOn, List<Card> cards, Period currentPeriod) {

		static Account of(Current current) {
			CreditAccount account = current.account();
			var period = current.period();
			return new Account(account.id(), account.bank(), account.alias().value(), account.notificationEnding(),
					account.terms().day(), account.terms().paymentDays(),
					account.spendingLimit() == null ? null : account.spendingLimit().toPlainString(),
					account.schedule().startsOn(), account.cards().stream().map(Card::of).toList(),
					new Period(period.number(), period.start(), period.cutoff(), period.paymentDue(),
							period.confirmed(), period.partial(), period.calendarKnown()));
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Account";
		}

	}

	record AccountList(List<Account> accounts) {
	}

	@GetMapping
	AccountList list(@AuthenticationPrincipal Jwt token) {
		return new AccountList(accounts.list(userId(token), sessionId(token)).stream().map(Account::of).toList());
	}

	@PostMapping
	ResponseEntity<Account> create(@AuthenticationPrincipal Jwt token, @RequestBody AccountRequest body) {
		Creation creation = accounts.create(userId(token), sessionId(token), body.requestId(), body.toDomain());
		return ResponseEntity.status(creation.created() ? HttpStatus.CREATED : HttpStatus.OK)
			.body(Account.of(creation.current()));
	}

	@PostMapping("/preview")
	AccountPreview preview(@RequestBody AccountTerms body) {
		return AccountPreview.of(accounts.preview(body.toDomain()));
	}

	@ExceptionHandler
	ErrorResponseException rejected(InvalidAccountException ex) {
		return switch (ex.reason()) {
			case INVALID_DATA -> problem(HttpStatus.BAD_REQUEST, null);
			case ALIAS_NOT_ALLOWED -> problem(HttpStatus.BAD_REQUEST, "/problems/alias-not-allowed");
			case START_OUT_OF_RANGE -> problem(HttpStatus.CONFLICT, "/problems/start-date-out-of-range");
		};
	}

	@ExceptionHandler
	ErrorResponseException conflicting(AccountConflictException ex) {
		return problem(HttpStatus.CONFLICT, switch (ex.reason()) {
			case ALREADY_CREATED -> "/problems/account-already-created";
			case LIMIT_REACHED -> "/problems/account-limit-reached";
		});
	}

	private static ErrorResponseException problem(HttpStatus status, String type) {
		ProblemDetail problem = ProblemDetail.forStatus(status);
		if (type != null) {
			problem.setType(URI.create(type));
		}
		return new ErrorResponseException(status, problem, null);
	}

	private static InvalidAccountException invalid() {
		return new InvalidAccountException(Reason.INVALID_DATA);
	}

	private static UUID userId(Jwt token) {
		return UUID.fromString(token.getSubject());
	}

	private static UUID sessionId(Jwt token) {
		return UUID.fromString(token.getClaimAsString("sid"));
	}

}
