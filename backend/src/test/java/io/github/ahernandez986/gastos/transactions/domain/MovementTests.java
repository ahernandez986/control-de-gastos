package io.github.ahernandez986.gastos.transactions.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import io.github.ahernandez986.gastos.transactions.domain.InvalidMovementException.Reason;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class MovementTests {

	private static final UUID ACCOUNT = UUID.randomUUID();

	private static final Merchant MERCHANT = new Merchant("Tienda Inventada");

	private static final LocalDate DATE = LocalDate.parse("2026-12-23");

	@ParameterizedTest
	@ValueSource(strings = { "Café Luna", "x", "Tienda 12345", "Sucursal 1234 caja 56 tel 7890", "24/7", "Súper 05/28",
			"7-Eleven", "Mercado 🛒" })
	void ordinaryMerchantsAreAccepted(String name) {
		assertThat(new Merchant(name).value()).isEqualTo(name);
	}

	@Test
	void theSpacesAroundAreRemovedAndTheLengthCountsCharacters() {
		assertThat(new Merchant("  Luna ").value()).isEqualTo("Luna");
		assertThat(new Merchant("🛒".repeat(60)).value()).hasSize(120);
		assertRejected(() -> new Merchant("🛒".repeat(61)), Reason.INVALID_DATA);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "", "   ", "a\nb", "a\u0000b", "a\u2028b", "\uD83D", "\u200b" })
	void textThatIsNotANameIsRejected(String name) {
		assertRejected(() -> new Merchant(name), Reason.INVALID_DATA);
	}

	@ParameterizedTest
	@ValueSource(strings = { "1234567890123", "5555666677778884", "Tienda 5555 6666 7777 8884", "5555-6666-7777-8884",
			"5555x6666x7777x8884", "５５５５６６６６７７７７８", "١٢٣٤٥٦٧٨٩٠١٢٣", "❶❷❸❹❺❻❼❽❾❶❷❸❹", "❿❿❿❿❿❿❿",
			"5555\u200b6666\u200b7777\u200b8" })
	void thirteenDigitsAreRejected(String name) {
		assertRejected(() -> new Merchant(name), Reason.MERCHANT_NOT_ALLOWED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "CAFE EL NINO", " Café  El\tNiño ", "café el niño", "ＣＡＦＥ EL NIÑO" })
	void theSameStoreWrittenInAnotherWayIsEqual(String name) {
		assertThat(Merchant.normalized(name)).isEqualTo("CAFE EL NINO");
	}

	@Test
	void twelveDigitsAreNotACardNumber() {
		assertThat(new Merchant("123456789012").value()).hasSize(12);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "0", "-0.01", "0.001", "0.009", "9999999.991", "10000000" })
	void amountsOutOfRangeAreRejected(BigDecimal amount) {
		assertRejected(() -> purchase(amount), Reason.INVALID_DATA);
	}

	@Test
	void equalAmountsAreEqualPurchases() {
		assertThat(purchase(new BigDecimal("5"))).isEqualTo(purchase(new BigDecimal("5.00")))
			.isNotEqualTo(purchase(new BigDecimal("5.01")));
		assertThat(purchase(new BigDecimal("0.01")).amount()).isEqualByComparingTo("0.01");
		assertThat(purchase(new BigDecimal("9999999.99")).amount()).isEqualByComparingTo("9999999.99");
	}

	@Test
	void theAccountTheMerchantAndTheDateAreRequired() {
		BigDecimal amount = BigDecimal.ONE;
		assertRejected(() -> new Movement(null, null, amount, MERCHANT, DATE, null), Reason.INVALID_DATA);
		assertRejected(() -> new Movement(ACCOUNT, null, amount, null, DATE, null), Reason.INVALID_DATA);
		assertRejected(() -> new Movement(ACCOUNT, null, amount, MERCHANT, null, null), Reason.INVALID_DATA);
	}

	@Test
	void nothingPrintsWhatThePersonWrote() {
		assertThat(purchase(BigDecimal.TEN)).hasToString("Movement");
		assertThat(MERCHANT).hasToString("Merchant");
	}

	private static Movement purchase(BigDecimal amount) {
		return new Movement(ACCOUNT, null, amount, MERCHANT, DATE, null);
	}

	private static void assertRejected(ThrowingCallable attempt, Reason reason) {
		assertThatExceptionOfType(InvalidMovementException.class).isThrownBy(attempt)
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(reason))
			.withMessage(reason.name());
	}

}
