package io.github.ahernandez986.gastos.cards.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class BusinessCalendarTests {

	private static final LocalDate MONDAY_HOLIDAY = LocalDate.parse("2027-02-01");

	private final BusinessCalendar calendar = BusinessCalendar.parse("""
			# A comment

			2027-02-01
			""");

	@Test
	void skipsWeekendsAndHolidaysInBothDirections() {
		LocalDate saturday = MONDAY_HOLIDAY.minusDays(2);
		LocalDate friday = MONDAY_HOLIDAY.minusDays(3);
		LocalDate tuesday = MONDAY_HOLIDAY.plusDays(1);

		assertThat(calendar.sameOrNext(saturday)).isEqualTo(tuesday);
		assertThat(calendar.sameOrPrevious(MONDAY_HOLIDAY)).isEqualTo(friday);
		assertThat(calendar.sameOrNext(friday)).isEqualTo(friday);
		assertThat(calendar.sameOrPrevious(tuesday)).isEqualTo(tuesday);
	}

	@Test
	void aYearWithoutHolidaysOnlySkipsWeekends() {
		assertThat(calendar.covers(2027)).isTrue();
		assertThat(calendar.covers(2028)).isFalse();
		assertThat(calendar.isBusinessDay(LocalDate.parse("2028-12-25"))).isTrue();
		assertThat(calendar.isBusinessDay(LocalDate.parse("2028-12-24"))).isFalse();
	}

	@Test
	void rejectsAnythingThatIsNotADate() {
		assertThatIllegalArgumentException().isThrownBy(() -> BusinessCalendar.parse("2027-02-30"))
			.withMessageContaining("2027-02-30");
	}

}
