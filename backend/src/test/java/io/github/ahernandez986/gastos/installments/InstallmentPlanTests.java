package io.github.ahernandez986.gastos.installments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class InstallmentPlanTests {

	/** The first three are mandatory cases of the specification. */
	@ParameterizedTest
	@CsvSource({ "12000.00, 12, 1000.00, 1000.00", "1000.00, 3, 333.33, 333.34", "1000.00, 6, 166.67, 166.65",
			"9999999.99, 24, 416666.67, 416666.58", "0.03, 3, 0.01, 0.01" })
	void theLastInstallmentAdjustsTheCents(BigDecimal amount, int months, String regular, String last) {
		InstallmentPlan plan = new InstallmentPlan(amount, months);

		assertThat(plan.regular()).isEqualTo(regular);
		assertThat(plan.last()).isEqualTo(last);
		assertThat(IntStream.range(1, months).mapToObj(plan::installment)).allSatisfy(
				installment -> assertThat(installment).isEqualTo(regular));
		assertThat(plan.installment(months)).isEqualTo(last);
	}

	@Test
	void theyAlwaysAddUpToTheAmount() {
		for (int months : InstallmentPlan.TERMS) {
			for (int cents = 1; cents <= 5_000; cents++) {
				BigDecimal amount = BigDecimal.valueOf(cents, 2);
				if (InstallmentPlan.isPossible(amount, months)) {
					InstallmentPlan plan = new InstallmentPlan(amount, months);
					assertThat(IntStream.rangeClosed(1, months).mapToObj(plan::installment))
						.allSatisfy(installment -> assertThat(installment).isPositive())
						.satisfies(all -> assertThat(all.stream().map(BigDecimal.class::cast)
							.reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo(amount));
				}
			}
		}
	}

	@Test
	void whatIsLeftGoesDownWithEachInstallment() {
		InstallmentPlan plan = new InstallmentPlan(new BigDecimal("1000.00"), 3);

		assertThat(IntStream.rangeClosed(0, 5).mapToObj(plan::from).map(BigDecimal::toPlainString))
			.containsExactly("1000.00", "1000.00", "666.67", "333.34", "0.00", "0.00");
	}

	@ParameterizedTest
	@ValueSource(ints = { -3, 0, 1, 2, 4, 13, 36 })
	void onlyTheDecidedTermsExist(int months) {
		assertThat(InstallmentPlan.isPossible(new BigDecimal("12000.00"), months)).isFalse();
		assertThatIllegalArgumentException().isThrownBy(() -> new InstallmentPlan(new BigDecimal("12000.00"), months));
	}

	/** 0.10 in 18 months rounds to 0.01, and 17 of them are already more than the amount. */
	@ParameterizedTest
	@CsvSource({ "0.02, 3, false", "0.10, 18, false", "0.10, 24, false", "0.17, 18, false", "0.18, 18, true" })
	void noInstallmentIsLeftWithoutACent(BigDecimal amount, int months, boolean possible) {
		assertThat(InstallmentPlan.isPossible(amount, months)).isEqualTo(possible);
	}

	@Test
	void theAmountIsNeverPrinted() {
		assertThat(new InstallmentPlan(new BigDecimal("12000.00"), 12)).hasToString("InstallmentPlan");
	}

}
