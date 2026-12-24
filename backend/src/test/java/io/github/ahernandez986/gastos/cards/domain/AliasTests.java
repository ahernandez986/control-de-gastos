package io.github.ahernandez986.gastos.cards.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import io.github.ahernandez986.gastos.cards.domain.InvalidAccountException.Reason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class AliasTests {

	@ParameterizedTest
	@ValueSource(strings = { "Clásica", "x", "Compras en línea 🛒", "Oro 4444", "Visa 2027", "Banco 1 y 2", "13/28",
			"Plan 24", "Día 5 de 30", "24/7", "Núm. 28" })
	void namesWithUpToFourDigitsAreAccepted(String name) {
		assertThat(new Alias(name).value()).isEqualTo(name);
	}

	@Test
	void theSpacesAroundAreRemovedAndTheLengthCountsCharacters() {
		assertThat(new Alias("  Oro ").value()).isEqualTo("Oro");
		assertThat(new Alias("🛒".repeat(30)).value()).hasSize(60);
		assertRejected("🛒".repeat(31), Reason.INVALID_DATA);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "", "   ", "a\nb", "a\u0000b", "a\u2028b", "\uD83D" })
	void textThatIsNotANameIsRejected(String name) {
		assertRejected(name, Reason.INVALID_DATA);
	}

	@ParameterizedTest
	@ValueSource(strings = { "11112", "Oro 1111 2", "1-1-1-1-1", "1a1b1c1d1", "１１１１１", "١١١١١", "①①①①①", "❶❷❸❹❺" })
	void moreThanFourDigitsAreRejected(String name) {
		assertRejected(name, Reason.ALIAS_NOT_ALLOWED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "Oro 05/28", "5/28", "12-28", "05.28", "05 28", "5 / 28", "０５/２８", "vence 1/28", "05·28",
			"Oro05/28x", "05//28", "05 -- 28", "28/05", "28 05", "❶❷/❷❽" })
	void expiryDatesAreRejected(String name) {
		assertRejected(name, Reason.ALIAS_NOT_ALLOWED);
	}

	private static void assertRejected(String name, Reason reason) {
		assertThatExceptionOfType(InvalidAccountException.class).isThrownBy(() -> new Alias(name))
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(reason))
			.withMessage(reason.name());
	}

}
