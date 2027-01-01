package io.github.ahernandez986.gastos.transactions.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.CurrentSessions;
import io.github.ahernandez986.gastos.cards.AccountDays;
import io.github.ahernandez986.gastos.cards.AccountDays.AccountPeriod;
import io.github.ahernandez986.gastos.installments.InstallmentPlan;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Cursor;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Days;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Filter;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.PastChange;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Totals;
import io.github.ahernandez986.gastos.transactions.domain.Category;
import io.github.ahernandez986.gastos.transactions.domain.Kind;
import io.github.ahernandez986.gastos.transactions.domain.PeriodSpending.Part;
import io.github.ahernandez986.gastos.transactions.domain.PurchaseRefunds;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** What the authenticated user can read. Its several queries see the same data. */
@Service
public class TransactionViews {

	private static final int PAGE = 100;

	private final CurrentSessions sessions;

	private final AccountDays accounts;

	private final MovementRules rules;

	private final RefundRules refunds;

	private final TransactionStore transactions;

	private final Clock clock;

	TransactionViews(CurrentSessions sessions, AccountDays accounts, MovementRules rules, RefundRules refunds,
			TransactionStore transactions, Clock clock) {
		this.sessions = sessions;
		this.accounts = accounts;
		this.rules = rules;
		this.refunds = refunds;
		this.transactions = transactions;
		this.clock = clock;
	}

	/**
	 * @param period null for the open one
	 * @param after null for the first page
	 */
	public record Query(UUID accountId, Integer period, Filter filter, Cursor after) {
	}

	/**
	 * @param next null in the last page
	 * @param earlier the purchases of earlier periods with an installment in this one, only in the first page
	 * @param counted what each purchase in installments and its refunds add to their period, by identifier
	 */
	public record Page(LocalDate today, AccountPeriod period, Totals totals, List<Stored> transactions, Cursor next,
			List<PlannedPurchase> earlier, Map<UUID, BigDecimal> counted) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Page";
		}

	}

	/** One of the terms that a purchase can have. */
	public record Option(InstallmentPlan plan, LocalDate firstCutoff, LocalDate lastCutoff) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Option";
		}

	}

	/**
	 * @param charged how many installments there are until the open period, included
	 * @param pending what comes after it
	 * @param cancelled how many the refunds took away
	 */
	public record Progress(int charged, BigDecimal pending, int cancelled) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Progress";
		}

	}

	/** To the next period, or back to the one of its date. */
	public enum Move {

		NEXT, BACK

	}

	/**
	 * @param move what the person can do with its period, or null if nothing
	 * @param purchase the one of a refund, or null if it has none
	 * @param refunds the ones of a purchase, the newest first
	 * @param refundable what is left to refund of a purchase, or null in a refund or a cancelled one
	 * @param changes the newest first
	 * @param options the terms that a purchase can have, or null in a refund or a cancelled one
	 * @param progress null if it is not in installments, or it is cancelled
	 * @param counted as in {@link Page}
	 */
	public record Detail(Stored transaction, AccountPeriod period, Move move, Stored purchase, List<Stored> refunds,
			BigDecimal refundable, List<PastChange> changes, List<Option> options, Progress progress,
			Map<UUID, BigDecimal> counted) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Detail";
		}

	}

	/** @throws AccountNotFoundException if the account, the card or the period is not of the user */
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public Page list(UUID userId, UUID sessionId, Query query) {
		sessions.requireOpen(userId, sessionId);
		LocalDate today = today();
		AccountPeriod period = accounts.findPeriod(userId, query.accountId(), query.period(), today)
			.orElseThrow(AccountNotFoundException::new);
		UUID card = query.filter().cardId();
		if (card != null && !period.cards().contains(card)) {
			throw new AccountNotFoundException();
		}
		Days days = new Days(userId, query.accountId(), period.number(), period.start(), period.cutoff());
		List<PlannedPurchase> planned = PlannedPurchase
			.allOf(transactions.planned(userId, List.of(query.accountId())), id -> period.calendar());
		Totals totals = withInstallments(transactions.totals(days, query.filter()), planned, period.number(),
				query.filter());
		List<PlannedPurchase> earlier = query.after() != null ? List.of() : planned.stream()
			.filter(purchase -> purchase.charges().numberIn(period.number()) > 1)
			.filter(purchase -> matches(query.filter(), purchase.purchase().movement().cardId(),
					purchase.purchase().category()))
			.toList();
		Map<UUID, BigDecimal> counted = PlannedPurchase.countedOf(planned);
		// One more than the page, to know whether there is another.
		List<Stored> found = transactions.list(days, query.filter(), query.after(), PAGE + 1);
		if (found.size() <= PAGE) {
			return new Page(today, period, totals, found, null, earlier, counted);
		}
		Stored last = found.get(PAGE - 1);
		return new Page(today, period, totals, found.subList(0, PAGE),
				new Cursor(last.movement().date(), last.createdAt(), last.id()), earlier, counted);
	}

	private static Totals withInstallments(Totals others, List<PlannedPurchase> planned, int period, Filter filter) {
		BigDecimal spent = others.spent();
		BigDecimal matching = others.matching();
		for (PlannedPurchase purchase : planned) {
			for (Part part : purchase.partsIn(period)) {
				spent = spent.add(part.amount());
				if (matches(filter, part.cardId(), part.category())) {
					matching = matching.add(part.amount());
				}
			}
		}
		return new Totals(spent, others.count(), matching);
	}

	private static boolean matches(Filter filter, UUID cardId, Category category) {
		return (filter.cardId() == null || filter.cardId().equals(cardId))
				&& (filter.category() == null || filter.category().category() == category);
	}

	/** @throws TransactionNotFoundException if it is not of the user */
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public Detail find(UUID userId, UUID sessionId, UUID id) {
		sessions.requireOpen(userId, sessionId);
		Stored stored = transactions.find(userId, id).orElseThrow(TransactionNotFoundException::new);
		return detail(userId, stored, today());
	}

	/** Of a transaction that the caller has just read or changed. */
	Detail detail(UUID userId, Stored stored, LocalDate today) {
		boolean refund = stored.kind().type() == Kind.Type.REFUND;
		List<Stored> found = refund ? List.of() : transactions.refundsOf(userId, stored.id());
		if (stored.cancelled()) {
			// Nothing else can be done with it.
			return new Detail(stored, rules.periodOf(userId, stored, today), null, null, List.of(), null,
					transactions.changesOf(userId, stored.id()), null, null, Map.of());
		}
		BigDecimal refundable = refund ? null
				: new PurchaseRefunds(stored.movement(), found.stream().map(Stored::movement).toList()).refundable();
		AccountPeriod period = rules.periodOf(userId, stored, today);
		Stored purchase = refunds.purchaseOf(userId, stored.kind());
		PlannedPurchase planned = null;
		if (stored.installments() != null) {
			planned = PlannedPurchase.of(stored, found, period.calendar());
		}
		else if (purchase != null && purchase.installments() != null) {
			planned = PlannedPurchase.of(purchase, transactions.refundsOf(userId, purchase.id()), period.calendar());
		}
		return new Detail(stored, period, moveOf(userId, stored), purchase, found, refundable,
				transactions.changesOf(userId, stored.id()), refund ? null : optionsOf(stored, period),
				refund || planned == null ? null : progressOf(planned, period.calendar().periodOf(today)),
				planned == null ? Map.of() : planned.counted());
	}

	private static List<Option> optionsOf(Stored purchase, AccountPeriod period) {
		BigDecimal amount = purchase.movement().amount();
		int first = period.number();
		return InstallmentPlan.TERMS.stream()
			.filter(months -> InstallmentPlan.isPossible(amount, months))
			.map(months -> new Option(new InstallmentPlan(amount, months), period.cutoff(),
					period.calendar().cutoffOf(first + months - 1)))
			.toList();
	}

	private static Progress progressOf(PlannedPurchase planned, int open) {
		return new Progress(planned.charges().chargedUntil(open), planned.charges().pendingAfter(open),
				planned.charges().cancelled());
	}

	private Move moveOf(UUID userId, Stored stored) {
		if (stored.movedToPeriod() != null) {
			return Move.BACK;
		}
		return rules.nextPeriodOf(userId, stored.movement()) == null ? null : Move.NEXT;
	}

	private LocalDate today() {
		return LocalDate.ofInstant(clock.instant(), MovementRules.ZONE);
	}

}
