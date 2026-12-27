package io.github.ahernandez986.gastos.transactions.application;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import io.github.ahernandez986.gastos.cards.AccountCalendar;
import io.github.ahernandez986.gastos.installments.InstallmentPlan;
import io.github.ahernandez986.gastos.installments.PurchaseCharges;
import io.github.ahernandez986.gastos.installments.PurchaseCharges.Refund;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import io.github.ahernandez986.gastos.transactions.domain.PeriodSpending.Part;

/**
 * A purchase in installments with its refunds. The database does not know the periods, so it leaves them out
 * of its sums, and every total adds them from here.
 *
 * @param refunds in the order of their periods, the same as in the charges
 */
public record PlannedPurchase(Stored purchase, List<Stored> refunds, PurchaseCharges charges) {

	private static final Comparator<Stored> OLDEST_FIRST = Comparator
		.comparing((Stored stored) -> stored.movement().date())
		.thenComparing(Stored::createdAt)
		.thenComparing(Stored::id);

	/** @param refunds in any order */
	static PlannedPurchase of(Stored purchase, List<Stored> refunds, AccountCalendar calendar) {
		// By period before than by date: someone may have moved one of them to the next period.
		List<Stored> ordered = refunds.stream()
			.sorted(Comparator.comparing((Stored refund) -> periodOf(refund, calendar)).thenComparing(OLDEST_FIRST))
			.toList();
		return new PlannedPurchase(purchase, ordered,
				new PurchaseCharges(new InstallmentPlan(purchase.movement().amount(), purchase.installments()),
						periodOf(purchase, calendar),
						ordered.stream()
							.map(refund -> new Refund(periodOf(refund, calendar), refund.movement().amount()))
							.toList()));
	}

	/**
	 * The newest first.
	 * @param found what {@link TransactionStore#planned} returned
	 * @param calendars the one of each account
	 */
	public static List<PlannedPurchase> allOf(List<Stored> found, Function<UUID, AccountCalendar> calendars) {
		Map<UUID, List<Stored>> refunds = new HashMap<>();
		found.stream()
			.filter(stored -> stored.kind().linked())
			.forEach(refund -> refunds.computeIfAbsent(refund.kind().purchaseId(), id -> new ArrayList<>()).add(refund));
		return found.stream()
			.filter(stored -> !stored.kind().linked())
			.sorted(OLDEST_FIRST.reversed())
			.map(purchase -> of(purchase, refunds.getOrDefault(purchase.id(), List.of()),
					calendars.apply(purchase.movement().accountId())))
			.toList();
	}

	private static int periodOf(Stored stored, AccountCalendar calendar) {
		return stored.movedToPeriod() == null ? calendar.periodOf(stored.movement().date()) : stored.movedToPeriod();
	}

	/** What the purchase and its refunds add to that period. The refunds are negative. */
	public List<Part> partsIn(int period) {
		List<Part> parts = new ArrayList<>();
		if (charges.numberIn(period) > 0) {
			parts.add(part(purchase, charges.chargedIn(period)));
		}
		for (int i = 0; i < refunds.size(); i++) {
			if (charges.refunds().get(i).period() == period) {
				parts.add(part(refunds.get(i), charges.creditOf(i).negate()));
			}
		}
		return parts;
	}

	/** What each one adds to the total of its own period, by its identifier. */
	Map<UUID, BigDecimal> counted() {
		Map<UUID, BigDecimal> counted = new HashMap<>();
		counted.put(purchase.id(), charges.chargedIn(charges.firstPeriod()));
		for (int i = 0; i < refunds.size(); i++) {
			counted.put(refunds.get(i).id(), charges.creditOf(i).negate());
		}
		return counted;
	}

	static Map<UUID, BigDecimal> countedOf(List<PlannedPurchase> purchases) {
		Map<UUID, BigDecimal> counted = new HashMap<>();
		purchases.forEach(purchase -> counted.putAll(purchase.counted()));
		return counted;
	}

	private static Part part(Stored stored, BigDecimal amount) {
		return new Part(stored.movement().cardId(), stored.category(), amount);
	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "PlannedPurchase";
	}

}
