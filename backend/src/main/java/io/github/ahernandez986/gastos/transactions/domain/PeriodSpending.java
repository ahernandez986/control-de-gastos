package io.github.ahernandez986.gastos.transactions.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/** What was spent in one period, less its refunds, from the sum of each card and category. */
public final class PeriodSpending {

	private static final BigDecimal NOTHING = new BigDecimal("0.00");

	private static final int TOP_CATEGORIES = 3;

	private static final BigDecimal HUNDRED = new BigDecimal(100);

	private final List<Part> parts;

	/**
	 * @param cardId null for what has no card
	 * @param category null for what has no category
	 */
	public record Part(UUID cardId, Category category, BigDecimal amount) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Part";
		}

	}

	/** @param cardId null for what has no card */
	public record OfCard(UUID cardId, BigDecimal spent) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "OfCard";
		}

	}

	/**
	 * @param category null for what has no category
	 * @param percent of what all the categories with spending add up to
	 */
	public record OfCategory(Category category, BigDecimal spent, int percent) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "OfCategory";
		}

	}

	public PeriodSpending(List<Part> parts) {
		this.parts = List.copyOf(parts);
	}

	/** Negative if the refunds exceed the purchases. */
	public BigDecimal total() {
		return parts.stream().map(Part::amount).reduce(NOTHING, BigDecimal::add);
	}

	/** The one that spent the most first. */
	public List<OfCard> byCard() {
		return sumBy(Part::cardId).entrySet()
			.stream()
			.map(card -> new OfCard(card.getKey(), card.getValue()))
			.sorted(Comparator.comparing(OfCard::spent)
				.reversed()
				// Always the same order between equal ones.
				.thenComparing(OfCard::cardId, Comparator.nullsLast(Comparator.naturalOrder())))
			.toList();
	}

	/** The ones that spent the most, without the ones that spent nothing or have a balance in favor. */
	public List<OfCategory> topCategories() {
		Map<Category, BigDecimal> spent = sumBy(Part::category);
		spent.values().removeIf(amount -> amount.signum() <= 0);
		BigDecimal all = spent.values().stream().reduce(NOTHING, BigDecimal::add);
		return spent.entrySet()
			.stream()
			.map(category -> new OfCategory(category.getKey(), category.getValue(),
					category.getValue().multiply(HUNDRED).divide(all, 0, RoundingMode.HALF_UP).intValueExact()))
			.sorted(Comparator.comparing(OfCategory::spent)
				.reversed()
				.thenComparing(OfCategory::category, Comparator.nullsLast(Comparator.naturalOrder())))
			.limit(TOP_CATEGORIES)
			.toList();
	}

	/** Accepts null keys. */
	private <T> Map<T, BigDecimal> sumBy(Function<Part, T> key) {
		Map<T, BigDecimal> sums = new HashMap<>();
		parts.forEach(part -> sums.merge(key.apply(part), part.amount(), BigDecimal::add));
		return sums;
	}

}
