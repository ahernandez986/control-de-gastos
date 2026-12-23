package io.github.ahernandez986.gastos.cards.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.LocalDate;
import java.time.Year;
import java.util.stream.Stream;

import io.github.ahernandez986.gastos.cards.domain.BusinessCalendar;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The file against the text of the CNBV, which names some holidays by their weekday. */
class BankHolidaysTests {

	private final BusinessCalendar calendar;

	BankHolidaysTests() throws IOException {
		calendar = new BusinessCalendarConfiguration().businessCalendar();
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			2026 | 01-01 02-02 03-16 04-02 04-03 05-01 09-16 11-02 11-16 12-12 12-25
			2027 | 01-01 02-01 03-15 03-25 03-26 05-01 09-16 11-02 11-15 12-12 12-25
			""")
	void onlyThePublishedDaysAndWeekendsAreClosed(int year, String holidays) {
		Stream<LocalDate> closed = Year.of(year)
			.atDay(1)
			.datesUntil(Year.of(year + 1).atDay(1))
			.filter(date -> !calendar.isBusinessDay(date))
			.filter(date -> date.getDayOfWeek().getValue() < 6);

		assertThat(calendar.covers(year)).isTrue();
		assertThat(closed).containsExactlyElementsOf(Stream.of(holidays.split(" "))
			.map(day -> LocalDate.parse(year + "-" + day))
			.filter(date -> date.getDayOfWeek().getValue() < 6)
			.toList());
	}

	@Test
	void theNextYearIsNotPublishedYet() {
		assertThat(calendar.covers(2028)).isFalse();
	}

}
