package io.github.ahernandez986.gastos.transactions.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import io.github.ahernandez986.gastos.transactions.domain.PeriodSpending.OfCard;
import io.github.ahernandez986.gastos.transactions.domain.PeriodSpending.OfCategory;
import io.github.ahernandez986.gastos.transactions.domain.PeriodSpending.Part;
import org.junit.jupiter.api.Test;

/** Every amount here is invented. */
class PeriodSpendingTests {

	private static final UUID ONE = new UUID(0, 1);

	private static final UUID TWO = new UUID(0, 2);

	@Test
	void withoutTransactionsThereIsNothing() {
		PeriodSpending nothing = new PeriodSpending(List.of());

		assertThat(nothing.total()).isEqualTo(new BigDecimal("0.00"));
		assertThat(nothing.byCard()).isEmpty();
		assertThat(nothing.topCategories()).isEmpty();
	}

	@Test
	void theCardsGoFromTheOneThatSpentTheMost() {
		PeriodSpending spending = new PeriodSpending(List.of(part(ONE, Category.HEALTH, "10.00"),
				part(TWO, Category.HEALTH, "15.00"), part(ONE, null, "20.00"), part(null, null, "15.00"),
				part(new UUID(0, 3), Category.HOME, "-5.00")));

		assertThat(spending.total()).isEqualTo(new BigDecimal("55.00"));
		assertThat(spending.byCard()).containsExactly(new OfCard(ONE, new BigDecimal("30.00")),
				new OfCard(TWO, new BigDecimal("15.00")), new OfCard(null, new BigDecimal("15.00")),
				new OfCard(new UUID(0, 3), new BigDecimal("-5.00")));
	}

	/** The refunds of a category do not change the share of the others. */
	@Test
	void onlyTheThreeCategoriesThatSpentTheMostCount() {
		PeriodSpending spending = new PeriodSpending(List.of(part(ONE, Category.HEALTH, "30.00"),
				part(TWO, Category.HEALTH, "20.00"), part(ONE, null, "25.00"), part(ONE, Category.TRAVEL, "15.00"),
				part(ONE, Category.HOME, "10.00"), part(ONE, Category.CLOTHING, "-90.00"),
				part(ONE, Category.EDUCATION, "0.00")));

		assertThat(spending.topCategories()).containsExactly(
				new OfCategory(Category.HEALTH, new BigDecimal("50.00"), 50),
				new OfCategory(null, new BigDecimal("25.00"), 25),
				new OfCategory(Category.TRAVEL, new BigDecimal("15.00"), 15));
	}

	@Test
	void aBalanceInFavorHasNoCategories() {
		PeriodSpending refunded = new PeriodSpending(List.of(part(ONE, Category.HEALTH, "-3.00")));

		assertThat(refunded.total()).isEqualTo(new BigDecimal("-3.00"));
		assertThat(refunded.topCategories()).isEmpty();
	}

	private static Part part(UUID card, Category category, String amount) {
		return new Part(card, category, new BigDecimal(amount));
	}

}
