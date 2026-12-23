package io.github.ahernandez986.gastos.cards.domain;

import java.time.YearMonth;
import java.util.Objects;

/** The terms of an account from one of its periods on, whose cutoff belongs to the first month. */
public record CutoffRule(int fromPeriod, YearMonth firstMonth, CutoffTerms terms) {

	public CutoffRule {
		Objects.requireNonNull(firstMonth);
		Objects.requireNonNull(terms);
		if (fromPeriod < 1) {
			throw new IllegalArgumentException("Periods start at 1");
		}
	}

	YearMonth monthOf(int period) {
		return firstMonth.plusMonths(period - fromPeriod);
	}

}
