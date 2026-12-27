package io.github.ahernandez986.gastos.installments;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.github.ahernandez986.gastos.installments.PurchaseCharges.Refund;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** A purchase of 12,000 pesos in 12 installments, from the period 5 to the 16. */
class PurchaseChargesTests {

	private static final int FIRST = 5;

	private static final int LAST = 16;

	@Test
	void eachPeriodHasOneInstallment() {
		PurchaseCharges charges = charges();

		assertThat(IntStream.of(4, 5, 16, 17).map(charges::numberIn)).containsExactly(0, 1, 12, 0);
		assertThat(charges.chargedIn(FIRST - 1)).isEqualTo("0.00");
		assertThat(charges.chargedIn(FIRST)).isEqualTo("1000.00");
		assertThat(charges.chargedIn(LAST)).isEqualTo("1000.00");
		assertThat(charges.chargedIn(LAST + 1)).isEqualTo("0.00");
	}

	@ParameterizedTest
	@CsvSource({ "4, 0, 12000.00", "5, 1, 11000.00", "7, 3, 9000.00", "16, 12, 0.00", "40, 12, 0.00" })
	void whatIsPendingIsWhatComesAfterThePeriod(int period, int charged, String pending) {
		assertThat(charges().chargedUntil(period)).isEqualTo(charged);
		assertThat(charges().pendingAfter(period)).isEqualTo(pending);
		assertThat(charges().cancelled()).isZero();
	}

	@Test
	void aPartialRefundCountsWholeAndTheInstallmentsGoOn() {
		PurchaseCharges charges = charges(refund(7, "11999.99"));

		assertThat(charges.creditOf(0)).isEqualTo("11999.99");
		assertThat(charges.chargedIn(LAST)).isEqualTo("1000.00");
		assertThat(charges.cancelled()).isZero();
		assertThat(charges.pendingAfter(7)).isEqualTo("9000.00");
	}

	/** Mandatory case of the specification. */
	@Test
	void aTotalRefundAfterThreeInstallmentsCancelsNineAndCreditsThree() {
		PurchaseCharges charges = charges(refund(FIRST + 3, "12000.00"));

		assertThat(charges.creditOf(0)).isEqualTo("3000.00");
		assertThat(charges.cancelled()).isEqualTo(9);
		assertThat(charges.numberIn(FIRST + 2)).isEqualTo(3);
		assertThat(charges.numberIn(FIRST + 3)).isZero();
		assertThat(charges.chargedUntil(LAST)).isEqualTo(3);
		assertThat(charges.pendingAfter(FIRST)).isEqualTo("2000.00");
		assertThat(charges.pendingAfter(FIRST + 3)).isEqualTo("0.00");
	}

	/** Also before the first one, because the purchase can be moved to the next period and its refund not. */
	@ParameterizedTest
	@CsvSource({ "4, 0.00, 12", "5, 0.00, 12", "6, 1000.00, 11", "16, 11000.00, 1", "17, 12000.00, 0",
			"30, 12000.00, 0" })
	void aTotalRefundCreditsWhatWasCharged(int period, String credit, int cancelled) {
		PurchaseCharges charges = charges(refund(period, "12000.00"));

		assertThat(charges.creditOf(0)).isEqualTo(credit);
		assertThat(charges.cancelled()).isEqualTo(cancelled);
	}

	/** The last one gives back 4,000 and cancels 10,000, so it adds 6,000: 2,000 were charged and 8,000 already given back. */
	@Test
	void theRefundThatCompletesTheAmountSettlesTheDifference() {
		PurchaseCharges charges = charges(refund(6, "8000.00"), refund(7, "4000.00"));

		assertThat(charges.creditOf(0)).isEqualTo("8000.00");
		assertThat(charges.creditOf(1)).isEqualTo("-6000.00");
		assertThat(charges.cancelled()).isEqualTo(10);
	}

	@Test
	void everythingEndsUpInWhatWasNotRefunded() {
		for (int first = FIRST - 1; first <= LAST + 1; first++) {
			for (int second = first; second <= LAST + 1; second++) {
				assertThat(total(charges(refund(first, "12000.00")))).isEqualByComparingTo("0");
				assertThat(total(charges(refund(first, "7000.01"), refund(second, "4999.99")))).isEqualByComparingTo("0");
				assertThat(total(charges(refund(first, "7000.00"), refund(second, "4999.99")))).isEqualByComparingTo("0.01");
			}
		}
	}

	@Test
	void theAmountsAreNeverPrinted() {
		assertThat(charges()).hasToString("PurchaseCharges");
		assertThat(refund(1, "1.00")).hasToString("Refund");
	}

	private static BigDecimal total(PurchaseCharges charges) {
		BigDecimal charged = IntStream.rangeClosed(1, LAST + 5)
			.mapToObj(charges::chargedIn)
			.reduce(BigDecimal.ZERO, BigDecimal::add);
		return IntStream.range(0, charges.refunds().size()).mapToObj(charges::creditOf).reduce(charged, BigDecimal::subtract);
	}

	private static PurchaseCharges charges(Refund... refunds) {
		return new PurchaseCharges(new InstallmentPlan(new BigDecimal("12000.00"), 12), FIRST,
				Stream.of(refunds).toList());
	}

	private static Refund refund(int period, String amount) {
		return new Refund(period, new BigDecimal(amount));
	}

}
