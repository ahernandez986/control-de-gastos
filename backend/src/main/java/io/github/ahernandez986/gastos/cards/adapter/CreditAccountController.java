package io.github.ahernandez986.gastos.cards.adapter;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.ahernandez986.gastos.cards.TransactionHistory.LastUse;
import io.github.ahernandez986.gastos.cards.application.AccountChanges;
import io.github.ahernandez986.gastos.cards.application.AccountChanges.NewTerms;
import io.github.ahernandez986.gastos.cards.application.AccountChanges.Target;
import io.github.ahernandez986.gastos.cards.application.AccountConflictException;
import io.github.ahernandez986.gastos.cards.application.AccountNotFoundException;
import io.github.ahernandez986.gastos.cards.application.CreditAccounts;
import io.github.ahernandez986.gastos.cards.application.CreditAccounts.Creation;
import io.github.ahernandez986.gastos.cards.application.CreditAccounts.Current;
import io.github.ahernandez986.gastos.cards.application.CreditAccounts.Overview;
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
import io.github.ahernandez986.gastos.cards.domain.StatementPeriod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The user and the session always come from the access token, never from the request. */
@RestController
@RequestMapping("/api/v1/credit-accounts")
class CreditAccountController {

	/** Up to 10 digits before the point, as in the database. */
	private static final Pattern AMOUNT = Pattern.compile("(0|[1-9][0-9]{0,9})\\.[0-9]{2}");

	private final CreditAccounts accounts;

	private final AccountChanges changes;

	CreditAccountController(CreditAccounts accounts, AccountChanges changes) {
		this.accounts = accounts;
		this.changes = changes;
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

		NewCard toDomain() {
			return new NewCard(ending, type, alias == null ? null : new Alias(alias));
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "CardRequest";
		}

	}

	record AccountRequest(UUID requestId, Bank bank, String alias, String notificationEnding, Integer cutoffDay,
			Integer paymentDays, String spendingLimit, LocalDate startsOn, List<CardRequest> cards) {

		NewAccount toDomain() {
			if (requestId == null || cards == null || cards.contains(null)) {
				throw invalid();
			}
			return new NewAccount(bank, new Alias(alias), notificationEnding,
					new AccountTerms(bank, cutoffDay, paymentDays).toDomain(),
					limit(spendingLimit), startsOn, cards.stream().map(CardRequest::toDomain).toList());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "AccountRequest";
		}

	}

	record TermsRequest(Integer cutoffDay, Integer paymentDays) {

		NewTerms toDomain() {
			// The same limits, whatever the bank.
			CutoffTerms terms = new AccountTerms(Bank.BANAMEX, cutoffDay, paymentDays).toDomain();
			return new NewTerms(terms.day(), terms.paymentDays());
		}

	}

	record DetailsRequest(Integer version, String alias, String notificationEnding, Integer cutoffDay,
			Integer paymentDays, String spendingLimit) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "DetailsRequest";
		}

	}

	record ArchiveRequest(Integer version, Boolean archived) {
	}

	/** @param replaces only for a new card */
	record AddedCardRequest(Integer version, String ending, CardType type, String alias, UUID replaces) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "AddedCardRequest";
		}

	}

	record CardChangesRequest(Integer version, String ending, CardType type, String alias, Boolean active) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "CardChangesRequest";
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
	record Card(UUID id, String ending, CardType type, String alias, boolean active, boolean hasTransactions) {

		static Card of(CreditAccount.Card card, Current current) {
			return new Card(card.id(), card.ending(), card.type(), card.alias() == null ? null : card.alias().value(),
					card.active(), current.hasTransactions(card.id()));
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Card";
		}

	}

	record Period(int number, LocalDate start, LocalDate cutoff, LocalDate paymentDue, boolean confirmed,
			boolean partial, boolean calendarKnown) {

		static Period of(StatementPeriod period) {
			return new Period(period.number(), period.start(), period.cutoff(), period.paymentDue(), period.confirmed(),
					period.partial(), period.calendarKnown());
		}

	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Account(UUID id, int version, Bank bank, String alias, String notificationEnding, int cutoffDay,
			int paymentDays, String spendingLimit, LocalDate startsOn, boolean archived, boolean hasTransactions,
			List<Card> cards, Period currentPeriod, String spent) {

		static Account of(Current current) {
			CreditAccount account = current.account();
			return new Account(account.id(), account.version(), account.bank(), account.alias().value(),
					account.notificationEnding(), account.terms().day(), account.terms().paymentDays(),
					account.spendingLimit() == null ? null : account.spendingLimit().toPlainString(),
					account.schedule().startsOn(), account.archived(), current.hasTransactions(account.id()),
					account.cards().stream().map(card -> Card.of(card, current)).toList(), Period.of(current.period()),
					current.spent().toPlainString());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Account";
		}

	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record LastUsed(UUID accountId, UUID cardId) {

		static LastUsed of(LastUse use) {
			return use == null ? null : new LastUsed(use.accountId(), use.cardId());
		}

	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record AccountList(LocalDate today, LastUsed lastUsed, List<Account> accounts) {
	}

	@GetMapping
	AccountList list(@AuthenticationPrincipal Jwt token) {
		Overview overview = accounts.list(userId(token), sessionId(token));
		return new AccountList(overview.today(), LastUsed.of(overview.lastUse()),
				overview.accounts().stream().map(Account::of).toList());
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

	@PostMapping("/{accountId}/preview")
	Period previewChanges(@AuthenticationPrincipal Jwt token, @PathVariable UUID accountId,
			@RequestBody TermsRequest body) {
		return Period.of(changes.preview(userId(token), sessionId(token), accountId, body.toDomain()));
	}

	@PutMapping("/{accountId}")
	Account edit(@AuthenticationPrincipal Jwt token, @PathVariable UUID accountId, @RequestBody DetailsRequest body) {
		return Account.of(changes.edit(target(token, accountId, body.version()), new Alias(body.alias()),
				body.notificationEnding(), limit(body.spendingLimit()),
				new TermsRequest(body.cutoffDay(), body.paymentDays()).toDomain()));
	}

	@PutMapping("/{accountId}/archived")
	Account archive(@AuthenticationPrincipal Jwt token, @PathVariable UUID accountId,
			@RequestBody ArchiveRequest body) {
		return Account.of(changes.archive(target(token, accountId, body.version()), required(body.archived())));
	}

	@DeleteMapping("/{accountId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal Jwt token, @PathVariable UUID accountId, @RequestParam int version) {
		changes.delete(target(token, accountId, version));
	}

	@PostMapping("/{accountId}/cards")
	@ResponseStatus(HttpStatus.CREATED)
	Account addCard(@AuthenticationPrincipal Jwt token, @PathVariable UUID accountId,
			@RequestBody AddedCardRequest body) {
		return Account.of(changes.addCard(target(token, accountId, body.version()),
				new CardRequest(body.ending(), body.type(), body.alias()).toDomain(), body.replaces()));
	}

	@PutMapping("/{accountId}/cards/{cardId}")
	Account editCard(@AuthenticationPrincipal Jwt token, @PathVariable UUID accountId, @PathVariable UUID cardId,
			@RequestBody CardChangesRequest body) {
		return Account.of(changes.editCard(target(token, accountId, body.version()), cardId,
				new CardRequest(body.ending(), body.type(), body.alias()).toDomain(), required(body.active())));
	}

	@DeleteMapping("/{accountId}/cards/{cardId}")
	Account deleteCard(@AuthenticationPrincipal Jwt token, @PathVariable UUID accountId, @PathVariable UUID cardId,
			@RequestParam int version) {
		return Account.of(changes.deleteCard(target(token, accountId, version), cardId));
	}

	@ExceptionHandler
	ErrorResponseException unknown(AccountNotFoundException ex) {
		return problem(HttpStatus.NOT_FOUND, null);
	}

	@ExceptionHandler
	ErrorResponseException rejected(InvalidAccountException ex) {
		return switch (ex.reason()) {
			case INVALID_DATA -> problem(HttpStatus.BAD_REQUEST, null);
			case ALIAS_NOT_ALLOWED -> problem(HttpStatus.BAD_REQUEST, "/problems/alias-not-allowed");
			case START_OUT_OF_RANGE -> problem(HttpStatus.CONFLICT, "/problems/start-date-out-of-range");
			case ENDING_TAKEN -> problem(HttpStatus.CONFLICT, "/problems/card-ending-taken");
			case CARD_LIMIT_REACHED -> problem(HttpStatus.CONFLICT, "/problems/card-limit-reached");
			case LAST_ACTIVE_CARD -> problem(HttpStatus.CONFLICT, "/problems/last-active-card");
		};
	}

	@ExceptionHandler
	ErrorResponseException conflicting(AccountConflictException ex) {
		return problem(HttpStatus.CONFLICT, switch (ex.reason()) {
			case ALREADY_CREATED -> "/problems/account-already-created";
			case LIMIT_REACHED -> "/problems/account-limit-reached";
			case CHANGED -> "/problems/account-changed";
			case HAS_TRANSACTIONS -> "/problems/has-transactions";
		});
	}

	private static ErrorResponseException problem(HttpStatus status, String type) {
		ProblemDetail problem = ProblemDetail.forStatus(status);
		if (type != null) {
			problem.setType(URI.create(type));
		}
		return new ErrorResponseException(status, problem, null);
	}

	private static BigDecimal limit(String amount) {
		if (amount != null && !AMOUNT.matcher(amount).matches()) {
			throw invalid();
		}
		return amount == null ? null : new BigDecimal(amount);
	}

	private static <T> T required(T value) {
		if (value == null) {
			throw invalid();
		}
		return value;
	}

	private static Target target(Jwt token, UUID accountId, Integer version) {
		return new Target(userId(token), sessionId(token), accountId, required(version));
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
