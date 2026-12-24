package io.github.ahernandez986.gastos.cards.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class NewAccountTests {

	private static final CutoffTerms TERMS = new CutoffTerms(10, CutoffType.PREVIOUS_BUSINESS_DAY, 20);

	private static final LocalDate START = LocalDate.parse("2026-12-11");

	@Test
	void theCutoffFollowsTheBank() {
		assertThat(Bank.BANAMEX.cutoffType()).isEqualTo(CutoffType.PREVIOUS_BUSINESS_DAY);
		assertThat(Bank.BANORTE.cutoffType()).isEqualTo(CutoffType.NEXT_BUSINESS_DAY);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "", "11", "1111", "11a", "１１１", "111 " })
	void cardsOfBanamexHaveThreeDigits(String ending) {
		assertThat(account(Bank.BANAMEX, null, "111", "222").cards()).hasSize(2);
		assertRejected(() -> account(Bank.BANAMEX, null, new String[] { ending }));
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "", "444", "44444", "444a" })
	void banorteNeedsTheFourDigitsOfTheAccount(String ending) {
		assertThat(account(Bank.BANORTE, "4444").cards()).isEmpty();
		assertRejected(() -> account(Bank.BANORTE, ending));
		assertRejected(() -> account(Bank.BANORTE, "4444", "444"));
	}

	@Test
	void banamexNeedsACardAndHasNoEndingOfItsOwn() {
		assertRejected(() -> account(Bank.BANAMEX, null));
		assertRejected(() -> account(Bank.BANAMEX, "4444", "111"));
	}

	@Test
	void twoCardsCannotHaveTheSameEnding() {
		assertRejected(() -> account(Bank.BANAMEX, null, "111", "111"));
	}

	@Test
	void anAccountHasUpToTwentyCards() {
		String[] endings = IntStream.range(100, 121).mapToObj(Integer::toString).toArray(String[]::new);

		assertThat(account(Bank.BANAMEX, null, List.of(endings).subList(0, 20).toArray(String[]::new)).cards())
			.hasSize(20);
		assertRejected(() -> account(Bank.BANAMEX, null, endings));
	}

	@ParameterizedTest
	@ValueSource(strings = { "0.00", "-1.00", "1.0", "1", "10000000000.00" })
	void theLimitIsAnAmountGreaterThanZero(String limit) {
		assertThat(withLimit("0.01").spendingLimit()).isEqualTo("0.01");
		assertThat(withLimit("9999999999.99").spendingLimit()).isEqualTo("9999999999.99");
		assertRejected(() -> withLimit(limit));
	}

	@Test
	void theOrderOfTheCardsDoesNotMatter() {
		NewAccount account = account(Bank.BANAMEX, null, "111", "222");

		assertThat(account.isSameAs(account(Bank.BANAMEX, null, "222", "111"))).isTrue();
		assertThat(account.isSameAs(account(Bank.BANAMEX, null, "111"))).isFalse();
		assertThat(withLimit("1.00").isSameAs(withLimit("2.00"))).isFalse();
		assertThat(withLimit("1.00").isSameAs(withLimit("1.00"))).isTrue();
	}

	@Test
	void nothingPrintsPersonalData() {
		NewAccount account = account(Bank.BANORTE, "4444", "5555");

		assertThat(account + " " + account.cards() + " " + account.alias()).doesNotContain("4444", "5555", "Inventada");
	}

	private static NewAccount account(Bank bank, String notificationEnding, String... endings) {
		return new NewAccount(bank, new Alias("Inventada"), notificationEnding, TERMS, null, START,
				Arrays.stream(endings).map(ending -> new NewCard(ending, CardType.PHYSICAL, null)).toList());
	}

	private static NewAccount withLimit(String limit) {
		return new NewAccount(Bank.BANORTE, new Alias("Inventada"), "4444", TERMS, new BigDecimal(limit), START,
				List.of());
	}

	private static void assertRejected(ThrowingCallable creation) {
		assertThatExceptionOfType(InvalidAccountException.class).isThrownBy(creation)
			.withMessage(InvalidAccountException.Reason.INVALID_DATA.name());
	}

}
