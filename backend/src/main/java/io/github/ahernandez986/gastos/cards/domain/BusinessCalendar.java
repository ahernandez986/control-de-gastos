package io.github.ahernandez986.gastos.cards.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.stream.Collectors;

/** Days when Mexican banks open. A year without holidays is not published yet, so it only skips weekends. */
public final class BusinessCalendar {

	private final Set<LocalDate> holidays;

	private final Set<Integer> years;

	public BusinessCalendar(Set<LocalDate> holidays) {
		this.holidays = Set.copyOf(holidays);
		this.years = holidays.stream().map(LocalDate::getYear).collect(Collectors.toUnmodifiableSet());
	}

	/** One date per line, such as 2027-01-01. Empty lines and those that start with # do not count. */
	public static BusinessCalendar parse(String text) {
		try {
			return new BusinessCalendar(text.lines()
				.map(String::strip)
				.filter(line -> !line.isEmpty() && !line.startsWith("#"))
				.map(LocalDate::parse)
				.collect(Collectors.toSet()));
		}
		catch (DateTimeParseException ex) {
			throw new IllegalArgumentException("Invalid date in the bank holidays: " + ex.getParsedString(), ex);
		}
	}

	/** Whether the holidays of the year are known. */
	public boolean covers(int year) {
		return years.contains(year);
	}

	public boolean isBusinessDay(LocalDate date) {
		return date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY
				&& !holidays.contains(date);
	}

	/** The same date if banks open. */
	public LocalDate sameOrNext(LocalDate date) {
		LocalDate found = date;
		while (!isBusinessDay(found)) {
			found = found.plusDays(1);
		}
		return found;
	}

	/** The same date if banks open. */
	public LocalDate sameOrPrevious(LocalDate date) {
		LocalDate found = date;
		while (!isBusinessDay(found)) {
			found = found.minusDays(1);
		}
		return found;
	}

}
