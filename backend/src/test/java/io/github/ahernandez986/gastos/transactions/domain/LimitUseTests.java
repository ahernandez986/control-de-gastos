package io.github.ahernandez986.gastos.transactions.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Every amount here is invented. */
class LimitUseTests {

	@ParameterizedTest(name = "{0} of {1}: {2} percent, {3}, {4}")
	@CsvSource({
			"7999.00, 10000.00, 79, 2001.00, UNDER",
			"8000.00, 10000.00, 80, 2000.00, NEAR",
			"9999.99, 10000.00, 99, 0.01, NEAR",
			"10000.00, 10000.00, 100, 0.00, REACHED",
			"10001.00, 10000.00, 100, 1.00, EXCEEDED",
			"10000.01, 10000.00, 100, 0.01, EXCEEDED",
			"25000.00, 10000.00, 250, 15000.00, EXCEEDED",
			"0.00, 10000.00, 0, 10000.00, UNDER",
			// 80 percent of this limit is not a whole cent: 0.024.
			"0.02, 0.03, 66, 0.01, UNDER",
			// 79.99999 percent.
			"7999999.99, 10000000.00, 79, 2000000.01, UNDER",
			// The largest sums do not overflow.
			"9999999999.99, 0.01, 99999999999900, 9999999999.98, EXCEEDED",
	})
	void itTellsHowMuchIsLeftOrAbove(BigDecimal spent, BigDecimal limit, long percent, BigDecimal difference,
			LimitUse.State state) {
		assertThat(LimitUse.of(spent, limit)).isEqualTo(new LimitUse(limit, percent, difference, state));
	}

	@ParameterizedTest
	@CsvSource({ "-0.01, 10000.01", "-250.00, 10250.00", "-20000.00, 30000.00" })
	void aBalanceInFavorLeavesMoreThanTheLimit(BigDecimal spent, BigDecimal left) {
		BigDecimal limit = new BigDecimal("10000.00");

		assertThat(LimitUse.of(spent, limit)).isEqualTo(new LimitUse(limit, 0, left, LimitUse.State.UNDER));
	}

}
