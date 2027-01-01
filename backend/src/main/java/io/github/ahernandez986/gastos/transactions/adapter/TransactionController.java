package io.github.ahernandez986.gastos.transactions.adapter;

import java.math.BigDecimal;
import java.net.URI;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.ahernandez986.gastos.cards.AccountDays.AccountPeriod;
import io.github.ahernandez986.gastos.installments.InstallmentPlan;
import io.github.ahernandez986.gastos.installments.PurchaseCharges;
import io.github.ahernandez986.gastos.transactions.application.AccountNotFoundException;
import io.github.ahernandez986.gastos.transactions.application.PlannedPurchase;
import io.github.ahernandez986.gastos.transactions.application.RecordTransaction;
import io.github.ahernandez986.gastos.transactions.application.RecordTransaction.Recorded;
import io.github.ahernandez986.gastos.transactions.application.TransactionConflictException;
import io.github.ahernandez986.gastos.transactions.application.TransactionEdits;
import io.github.ahernandez986.gastos.transactions.application.TransactionEdits.Target;
import io.github.ahernandez986.gastos.transactions.application.TransactionNotFoundException;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.CategoryFilter;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Cursor;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Filter;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.PastChange;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import io.github.ahernandez986.gastos.transactions.application.TransactionViews;
import io.github.ahernandez986.gastos.transactions.application.TransactionViews.Detail;
import io.github.ahernandez986.gastos.transactions.application.TransactionViews.Move;
import io.github.ahernandez986.gastos.transactions.application.TransactionViews.Option;
import io.github.ahernandez986.gastos.transactions.application.TransactionViews.Page;
import io.github.ahernandez986.gastos.transactions.application.TransactionViews.Progress;
import io.github.ahernandez986.gastos.transactions.application.TransactionViews.Query;
import io.github.ahernandez986.gastos.transactions.domain.Category;
import io.github.ahernandez986.gastos.transactions.domain.FieldChange;
import io.github.ahernandez986.gastos.transactions.domain.InvalidMovementException;
import io.github.ahernandez986.gastos.transactions.domain.Kind;
import io.github.ahernandez986.gastos.transactions.domain.Merchant;
import io.github.ahernandez986.gastos.transactions.domain.Movement;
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
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** The user and the session always come from the access token, never from the request. */
@RestController
@RequestMapping("/api/v1/transactions")
class TransactionController {

	private static final Pattern AMOUNT = Pattern.compile("(0|[1-9][0-9]{0,6})\\.[0-9]{2}");

	/** What {@link #cursorOf} writes. */
	private static final Pattern CURSOR = Pattern
		.compile("([0-9]{4}-[0-9]{2}-[0-9]{2})_([0-9]{1,16})_([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})");

	private final RecordTransaction recording;

	private final TransactionEdits edits;

	private final TransactionViews views;

	TransactionController(RecordTransaction recording, TransactionEdits edits, TransactionViews views) {
		this.recording = recording;
		this.edits = edits;
		this.views = views;
	}

	/** @param type null for a purchase, which is what the first versions of the app recorded */
	record TransactionRequest(UUID requestId, Kind.Type type, UUID purchaseId, UUID accountId, UUID cardId,
			String amount, String merchant, LocalDate date, Category category) {

		Kind kind() {
			return new Kind(type == null ? Kind.Type.PURCHASE : type, purchaseId);
		}

		Movement toDomain() {
			require(requestId != null);
			return movement(accountId, cardId, amount, merchant, date, category);
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "TransactionRequest";
		}

	}

	record MoveRequest(Integer version, Boolean moved) {
	}

	record InstallmentPlanRequest(Integer version, Integer months) {
	}

	record ChangesRequest(Integer version, UUID accountId, UUID cardId, String amount, String merchant,
			LocalDate date, Category category) {

		Movement toDomain() {
			require(version != null);
			return movement(accountId, cardId, amount, merchant, date, category);
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "ChangesRequest";
		}

	}

	enum Status {

		CONFIRMED, CANCELLED

	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Transaction(UUID id, int version, Kind.Type type, UUID purchaseId, UUID accountId, UUID cardId,
			String amount, String merchant, LocalDate date, Category category, Status status, int periodNumber,
			boolean movedByHand, Integer installments, String counted) {

		static Transaction of(Stored stored, int periodNumber) {
			return of(stored, periodNumber, Map.of());
		}

		/** @param counted what each purchase in installments and its refunds add to their period, by identifier */
		static Transaction of(Stored stored, int periodNumber, Map<UUID, BigDecimal> counted) {
			Movement movement = stored.movement();
			return new Transaction(stored.id(), stored.version(), stored.kind().type(), stored.kind().purchaseId(),
					movement.accountId(), movement.cardId(),
					movement.amount().toPlainString(), movement.merchant().value(), movement.date(), stored.category(),
					stored.cancelled() ? Status.CANCELLED : Status.CONFIRMED, periodNumber, stored.movedToPeriod() != null, stored.installments(),
					counted.containsKey(stored.id()) ? counted.get(stored.id()).toPlainString() : null);
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Transaction";
		}

	}

	record Period(int number, LocalDate start, LocalDate cutoff, boolean confirmed, boolean open) {

		static Period of(AccountPeriod period) {
			return new Period(period.number(), period.start(), period.cutoff(), period.confirmed(), period.open());
		}

	}

	/** One of a purchase of an earlier period. */
	record EarlierInstallment(int number, String amount, Transaction purchase) {

		static EarlierInstallment of(PlannedPurchase planned, int period, Map<UUID, BigDecimal> counted) {
			PurchaseCharges charges = planned.charges();
			return new EarlierInstallment(charges.numberIn(period), charges.chargedIn(period).toPlainString(),
					Transaction.of(planned.purchase(), charges.firstPeriod(), counted));
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "EarlierInstallment";
		}

	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record TransactionList(LocalDate today, Period period, String spent, int count, String total,
			List<Transaction> transactions, List<EarlierInstallment> earlierInstallments, String nextCursor) {

		static TransactionList of(Page page) {
			AccountPeriod period = page.period();
			return new TransactionList(page.today(), Period.of(period), page.totals().spent().toPlainString(), page.totals().count(), page.totals().matching().toPlainString(),
					page.transactions()
						.stream()
						.map(stored -> Transaction.of(stored, period.number(), page.counted()))
						.toList(),
					page.earlier()
						.stream()
						.map(planned -> EarlierInstallment.of(planned, period.number(), page.counted()))
						.toList(),
					cursorOf(page.next()));
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "TransactionList";
		}

	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Change(FieldChange.Field field, String oldValue, String newValue, Instant changedAt) {

		static Change of(PastChange past) {
			return new Change(past.change().field(), past.change().oldValue(), past.change().newValue(),
					past.changedAt());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Change";
		}

	}

	/** The other side of a refund and its purchase. The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record LinkedTransaction(UUID id, String amount, String merchant, LocalDate date, String counted) {

		static LinkedTransaction of(Stored stored, Map<UUID, BigDecimal> counted) {
			Movement movement = stored.movement();
			return new LinkedTransaction(stored.id(), movement.amount().toPlainString(), movement.merchant().value(),
					movement.date(), counted.containsKey(stored.id()) ? counted.get(stored.id()).toPlainString() : null);
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "LinkedTransaction";
		}

	}

	record InstallmentOption(int months, String amount, String lastAmount, LocalDate firstCutoff,
			LocalDate lastCutoff) {

		static InstallmentOption of(Option option) {
			InstallmentPlan plan = option.plan();
			return new InstallmentOption(plan.months(), plan.regular().toPlainString(), plan.last().toPlainString(),
					option.firstCutoff(), option.lastCutoff());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "InstallmentOption";
		}

	}

	record InstallmentProgress(int charged, String pending, int cancelled) {

		static InstallmentProgress of(Progress progress) {
			return progress == null ? null
					: new InstallmentProgress(progress.charged(), progress.pending().toPlainString(), progress.cancelled());
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "InstallmentProgress";
		}

	}

	/** The contract leaves out what has no value. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record TransactionDetail(Transaction transaction, Period period, Move move, LinkedTransaction purchase,
			List<LinkedTransaction> refunds, String refundable, List<Change> changes,
			List<InstallmentOption> installmentOptions, InstallmentProgress installmentProgress) {

		static TransactionDetail of(Detail detail) {
			return new TransactionDetail(Transaction.of(detail.transaction(), detail.period().number(), detail.counted()),
					Period.of(detail.period()), detail.move(), detail.purchase() == null ? null : LinkedTransaction.of(detail.purchase(), detail.counted()),
					detail.refunds().stream().map(refund -> LinkedTransaction.of(refund, detail.counted())).toList(),
					detail.refundable() == null ? null : detail.refundable().toPlainString(),
					detail.changes().stream().map(Change::of).toList(),
					detail.options() == null ? null : detail.options().stream().map(InstallmentOption::of).toList(),
					InstallmentProgress.of(detail.progress()));
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "TransactionDetail";
		}

	}

	@GetMapping
	TransactionList list(@AuthenticationPrincipal Jwt token, @RequestParam UUID accountId,
			@RequestParam(required = false) Integer period, @RequestParam(required = false) UUID cardId,
			@RequestParam(required = false) String category, @RequestParam(required = false) String cursor) {
		return TransactionList.of(views.list(userId(token), sessionId(token),
				new Query(accountId, period, new Filter(cardId, categoryFilter(category)), cursor(cursor))));
	}

	@GetMapping("/{transactionId}")
	TransactionDetail find(@AuthenticationPrincipal Jwt token, @PathVariable UUID transactionId) {
		return TransactionDetail.of(views.find(userId(token), sessionId(token), transactionId));
	}

	@PutMapping("/{transactionId}")
	TransactionDetail edit(@AuthenticationPrincipal Jwt token, @PathVariable UUID transactionId,
			@RequestBody ChangesRequest body) {
		Movement edited = body.toDomain();
		return TransactionDetail
			.of(edits.edit(new Target(userId(token), sessionId(token), transactionId, body.version()), edited));
	}

	@PutMapping("/{transactionId}/period")
	TransactionDetail move(@AuthenticationPrincipal Jwt token, @PathVariable UUID transactionId,
			@RequestBody MoveRequest body) {
		require(body.version() != null && body.moved() != null);
		return TransactionDetail
			.of(edits.move(new Target(userId(token), sessionId(token), transactionId, body.version()), body.moved()));
	}

	@PutMapping("/{transactionId}/installment-plan")
	TransactionDetail spread(@AuthenticationPrincipal Jwt token, @PathVariable UUID transactionId,
			@RequestBody InstallmentPlanRequest body) {
		require(body.version() != null && body.months() != null);
		return TransactionDetail
			.of(edits.spread(new Target(userId(token), sessionId(token), transactionId, body.version()), body.months()));
	}

	@DeleteMapping("/{transactionId}/installment-plan")
	TransactionDetail payAtOnce(@AuthenticationPrincipal Jwt token, @PathVariable UUID transactionId,
			@RequestParam int version) {
		return TransactionDetail
			.of(edits.spread(new Target(userId(token), sessionId(token), transactionId, version), null));
	}

	@DeleteMapping("/{transactionId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal Jwt token, @PathVariable UUID transactionId, @RequestParam int version) {
		edits.delete(new Target(userId(token), sessionId(token), transactionId, version));
	}

	@PostMapping
	ResponseEntity<Transaction> create(@AuthenticationPrincipal Jwt token, @RequestBody TransactionRequest body) {
		Recorded recorded = recording.add(userId(token), sessionId(token), body.requestId(), body.kind(),
				body.toDomain());
		return ResponseEntity.status(recorded.created() ? HttpStatus.CREATED : HttpStatus.OK)
			.body(Transaction.of(recorded.transaction(), recorded.periodNumber()));
	}

	static UUID userId(Jwt token) {
		return UUID.fromString(token.getSubject());
	}

	static UUID sessionId(Jwt token) {
		return UUID.fromString(token.getClaimAsString("sid"));
	}

	private static Movement movement(UUID accountId, UUID cardId, String amount, String merchant, LocalDate date,
			Category category) {
		require(amount != null && AMOUNT.matcher(amount).matches());
		return new Movement(accountId, cardId, new BigDecimal(amount), new Merchant(merchant), date, category);
	}

	/** Only the names of the contract: Spring would also accept others, such as an empty one. */
	private static CategoryFilter categoryFilter(String name) {
		if (name == null) {
			return null;
		}
		if (name.equals("NONE")) {
			return new CategoryFilter(null);
		}
		return new CategoryFilter(Stream.of(Category.values())
			.filter(category -> category.name().equals(name))
			.findFirst()
			.orElseThrow(TransactionController::invalid));
	}

	private static String cursorOf(Cursor cursor) {
		return cursor == null ? null : "%s_%d_%s".formatted(cursor.date(),
				ChronoUnit.MICROS.between(Instant.EPOCH, cursor.createdAt()), cursor.id());
	}

	private static Cursor cursor(String text) {
		if (text == null) {
			return null;
		}
		Matcher parts = CURSOR.matcher(text);
		require(parts.matches());
		try {
			return new Cursor(LocalDate.parse(parts.group(1)),
					Instant.EPOCH.plus(Long.parseLong(parts.group(2)), ChronoUnit.MICROS), UUID.fromString(parts.group(3)));
		}
		catch (DateTimeException ex) {
			throw invalid();
		}
	}

	static void require(boolean valid) {
		if (!valid) {
			throw invalid();
		}
	}

	private static InvalidMovementException invalid() {
		return new InvalidMovementException(InvalidMovementException.Reason.INVALID_DATA);
	}

	@ExceptionHandler
	ErrorResponseException unknown(TransactionNotFoundException ex) {
		return problem(HttpStatus.NOT_FOUND, null);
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
		return problem(HttpStatus.BAD_REQUEST, switch (ex.reason()) {
			case INVALID_DATA -> null;
			case MERCHANT_NOT_ALLOWED -> "/problems/merchant-not-allowed";
		});
	}

	@ExceptionHandler
	ErrorResponseException conflicting(TransactionConflictException ex) {
		return conflict(ex);
	}

	static ErrorResponseException conflict(TransactionConflictException ex) {
		return problem(HttpStatus.CONFLICT, switch (ex.reason()) {
			case ALREADY_CREATED -> "/problems/transaction-already-created";
			case CHANGED -> "/problems/transaction-changed";
			case DATE_OUT_OF_RANGE -> "/problems/transaction-date-out-of-range";
			case ACCOUNT_ARCHIVED -> "/problems/account-archived";
			case DAILY_LIMIT_REACHED -> "/problems/daily-limit-reached";
			case DEMO_LIMIT_REACHED -> "/problems/demo-limit-reached";
			case DAILY_EDIT_LIMIT_REACHED -> "/problems/daily-edit-limit-reached";
			case REFUND_EXCEEDS_PURCHASE -> "/problems/refund-exceeds-purchase";
			case REFUND_BEFORE_PURCHASE -> "/problems/refund-before-purchase";
			case PURCHASE_HAS_REFUNDS -> "/problems/purchase-has-refunds";
			case NOT_NEAR_CONFIRMED_CUTOFF -> "/problems/not-near-confirmed-cutoff";
			case MOVED_TO_FUTURE_PERIOD -> "/problems/moved-to-future-period";
			case PURCHASE_CANCELLED -> "/problems/purchase-cancelled";
			case INSTALLMENTS_TOO_SMALL -> "/problems/installments-too-small";
		});
	}

	static ErrorResponseException problem(HttpStatus status, String type) {
		ProblemDetail problem = ProblemDetail.forStatus(status);
		if (type != null) {
			problem.setType(URI.create(type));
		}
		return new ErrorResponseException(status, problem, null);
	}

}
