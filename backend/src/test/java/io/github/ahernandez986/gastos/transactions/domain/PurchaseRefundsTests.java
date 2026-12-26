package io.github.ahernandez986.gastos.transactions.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.stream.Stream;

import io.github.ahernandez986.gastos.transactions.domain.PurchaseRefunds.Mismatch;
import org.junit.jupiter.api.Test;

class PurchaseRefundsTests {

	private static final UUID ACCOUNT = UUID.randomUUID();

	private static final LocalDate DATE = LocalDate.parse("2026-12-23");

	private static final Movement PURCHASE = movement(ACCOUNT, "500.00", DATE);

	@Test
	void whatIsLeftIsExact() {
		assertThat(of().refundable()).isEqualByComparingTo("500.00");
		assertThat(of(movement(ACCOUNT, "0.10", DATE), movement(ACCOUNT, "0.20", DATE)).refundable())
			.isEqualByComparingTo("499.70");
	}

	@Test
	void theyMatchUpToTheWholePurchase() {
		assertThat(of().mismatch()).isEmpty();
		assertThat(of(movement(ACCOUNT, "300.00", DATE), movement(ACCOUNT, "200.00", DATE.plusDays(90))).mismatch())
			.isEmpty();
		assertThat(of(movement(ACCOUNT, "300.00", DATE), movement(ACCOUNT, "200.01", DATE)).mismatch())
			.contains(Mismatch.EXCEEDS_PURCHASE);
	}

	@Test
	void noneIsBeforeThePurchaseOrInAnotherAccount() {
		Movement right = movement(ACCOUNT, "1.00", DATE);
		assertThat(of(right, movement(ACCOUNT, "1.00", DATE.minusDays(1))).mismatch()).contains(Mismatch.BEFORE_PURCHASE);
		assertThat(of(right, movement(UUID.randomUUID(), "1.00", DATE)).mismatch()).contains(Mismatch.OTHER_ACCOUNT);
	}

	@Test
	void onlyARefundHasAPurchase() {
		assertThat(new Kind(Kind.Type.PURCHASE, null).linked()).isFalse();
		assertThat(new Kind(Kind.Type.REFUND, null).linked()).isFalse();
		assertThat(new Kind(Kind.Type.REFUND, UUID.randomUUID()).linked()).isTrue();
		UUID purchase = UUID.randomUUID();
		assertThatExceptionOfType(InvalidMovementException.class)
			.isThrownBy(() -> new Kind(Kind.Type.PURCHASE, purchase));
		assertThatExceptionOfType(InvalidMovementException.class).isThrownBy(() -> new Kind(null, null));
	}

	@Test
	void theAmountsAreNeverPrinted() {
		assertThat(of()).hasToString("PurchaseRefunds");
	}

	private static PurchaseRefunds of(Movement... refunds) {
		return new PurchaseRefunds(PURCHASE, Stream.of(refunds).toList());
	}

	private static Movement movement(UUID account, String amount, LocalDate date) {
		return new Movement(account, null, new BigDecimal(amount), new Merchant("Tienda Inventada"), date, null);
	}

}
