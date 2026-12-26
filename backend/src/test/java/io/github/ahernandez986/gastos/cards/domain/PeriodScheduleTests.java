package io.github.ahernandez986.gastos.cards.domain;

import static io.github.ahernandez986.gastos.cards.domain.CutoffType.NEXT_BUSINESS_DAY;
import static io.github.ahernandez986.gastos.cards.domain.CutoffType.PREVIOUS_BUSINESS_DAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Every cutoff day here is invented. */
class PeriodScheduleTests {

	private static final int DAYS_TO_PAY = 20;

	/** The published holidays of 2026 and 2027, without the ones that fall on a weekend. */
	private static final BusinessCalendar CALENDAR = BusinessCalendar.parse("""
			2026-01-01
			2026-02-02
			2026-03-16
			2026-04-02
			2026-04-03
			2026-05-01
			2026-09-16
			2026-11-02
			2026-11-16
			2026-12-25
			2027-01-01
			2027-02-01
			2027-03-15
			2027-03-25
			2027-03-26
			2027-09-16
			2027-11-02
			2027-11-15
			""");

	/** Period 1 is paid on 2 February, 2 on 2 March and 3 on 30 March. */
	@Test
	void aClosedPeriodWaitsForItsPaymentUntilThatDay() {
		PeriodSchedule schedule = PeriodSchedule.open(LocalDate.parse("2026-12-11"),
				new CutoffTerms(10, PREVIOUS_BUSINESS_DAY, 20), LocalDate.parse("2026-12-23"), CALENDAR);

		assertThat(schedule.unpaidOn(LocalDate.parse("2027-01-08"))).isEmpty();
		assertThat(schedule.unpaidOn(LocalDate.parse("2027-01-09"))).containsExactly(schedule.period(1));
		assertThat(schedule.unpaidOn(LocalDate.parse("2027-02-02"))).containsExactly(schedule.period(1));
		assertThat(schedule.unpaidOn(LocalDate.parse("2027-02-03"))).isEmpty();
	}

	/** Fewer days to pay can make a later period due before an earlier one. */
	@Test
	void theFirstOneToPayGoesFirst() {
		CutoffTerms slow = new CutoffTerms(10, PREVIOUS_BUSINESS_DAY, 60);
		PeriodSchedule schedule = PeriodSchedule
			.open(LocalDate.parse("2026-12-11"), slow, LocalDate.parse("2026-12-23"), CALENDAR)
			.withTerms(new CutoffTerms(10, PREVIOUS_BUSINESS_DAY, 1), LocalDate.parse("2027-01-20"));

		assertThat(schedule.unpaidOn(LocalDate.parse("2027-02-11"))).extracting(StatementPeriod::number)
			.containsExactly(2, 1);
	}

	@ParameterizedTest(name = "{0}: day {1} of {2} closes on {3} and is paid on {4}")
	@CsvSource(delimiter = '|', textBlock = """
			# A business day
			PREVIOUS_BUSINESS_DAY | 15 | 2027-06 | 2027-06-15 | 2027-07-05
			NEXT_BUSINESS_DAY     | 15 | 2027-06 | 2027-06-15 | 2027-07-05
			# Saturday
			PREVIOUS_BUSINESS_DAY | 12 | 2027-06 | 2027-06-11 | 2027-07-02
			NEXT_BUSINESS_DAY     | 12 | 2027-06 | 2027-06-14 | 2027-07-05
			# Sunday
			PREVIOUS_BUSINESS_DAY | 13 | 2027-06 | 2027-06-11 | 2027-07-05
			NEXT_BUSINESS_DAY     | 13 | 2027-06 | 2027-06-14 | 2027-07-05
			# Sunday before a holiday, which also changes the month
			PREVIOUS_BUSINESS_DAY | 31 | 2027-01 | 2027-01-29 | 2027-02-22
			NEXT_BUSINESS_DAY     | 31 | 2027-01 | 2027-02-02 | 2027-02-22
			# 1 January, which also changes the year
			PREVIOUS_BUSINESS_DAY | 1  | 2027-01 | 2026-12-31 | 2027-01-21
			NEXT_BUSINESS_DAY     | 1  | 2027-01 | 2027-01-04 | 2027-01-25
			# Holy Friday
			PREVIOUS_BUSINESS_DAY | 26 | 2027-03 | 2027-03-24 | 2027-04-15
			NEXT_BUSINESS_DAY     | 26 | 2027-03 | 2027-03-29 | 2027-04-19
			# A holiday on Saturday that moves the cutoff to April
			PREVIOUS_BUSINESS_DAY | 1  | 2027-05 | 2027-04-30 | 2027-05-21
			NEXT_BUSINESS_DAY     | 1  | 2027-05 | 2027-05-03 | 2027-05-24
			# Months without that day
			PREVIOUS_BUSINESS_DAY | 31 | 2027-02 | 2027-02-26 | 2027-03-22
			NEXT_BUSINESS_DAY     | 31 | 2027-02 | 2027-03-01 | 2027-03-22
			PREVIOUS_BUSINESS_DAY | 31 | 2026-09 | 2026-09-30 | 2026-10-20
			# A leap year
			PREVIOUS_BUSINESS_DAY | 30 | 2028-02 | 2028-02-29 | 2028-03-20
			NEXT_BUSINESS_DAY     | 29 | 2028-02 | 2028-02-29 | 2028-03-20
			""")
	void theCutoffAndThePaymentFollowTheBank(CutoffType type, int day, YearMonth month, LocalDate cutoff,
			LocalDate paymentDue) {
		PeriodSchedule schedule = new PeriodSchedule(LocalDate.parse("2026-01-01"),
				List.of(new CutoffRule(1, month, terms(day, type))), Map.of(), CALENDAR);

		assertThat(schedule.period(1).cutoff()).isEqualTo(cutoff);
		assertThat(schedule.period(1).paymentDue()).isEqualTo(paymentDue);
	}

	@Test
	void theDaysToPayComeFromTheAccount() {
		CutoffTerms terms = new CutoffTerms(15, NEXT_BUSINESS_DAY, 10);

		assertThat(PeriodSchedule.open(date("2027-06-01"), terms, date("2027-06-01"), CALENDAR).period(1).paymentDue())
			.isEqualTo("2027-06-25");
	}

	@Test
	void aPeriodCrossesTheYear() {
		PeriodSchedule schedule = open("2026-12-14", 12, NEXT_BUSINESS_DAY);

		// 12 December 2026 is a Saturday.
		assertThat(schedule.period(1).cutoff()).isEqualTo("2026-12-14");
		assertThat(schedule.period(2).start()).isEqualTo("2026-12-15");
		assertThat(schedule.period(2).cutoff()).isEqualTo("2027-01-12");
	}

	@ParameterizedTest
	@EnumSource
	void everyDayBelongsToOnePeriod(CutoffType type) {
		LocalDate start = date("2026-01-01");
		for (int day = 1; day <= 31; day++) {
			PeriodSchedule schedule = open(start.toString(), day, type);
			StatementPeriod previous = schedule.period(1);
			for (LocalDate date = start; date.getYear() < 2029; date = date.plusDays(1)) {
				StatementPeriod period = schedule.periodOf(date);
				assertThat(period.contains(date)).isTrue();
				assertThat(period.paymentDue()).isAfter(period.cutoff());
				if (period.number() != previous.number()) {
					assertThat(period.number()).isEqualTo(previous.number() + 1);
					assertThat(previous.cutoff()).isEqualTo(date.minusDays(1));
					assertThat(period.start()).isEqualTo(date);
				}
				previous = period;
			}
			assertThat(previous.number()).as("one per month").isBetween(36, 37);
		}
	}

	// Start of the account.

	@Test
	void theFirstPeriodIsPartialOnlyIfTheAccountStartsLater() {
		LocalDate today = date("2027-06-20");
		CutoffTerms terms = terms(12, NEXT_BUSINESS_DAY);
		LocalDate earliest = PeriodSchedule.earliestStart(terms, today, CALENDAR);

		assertThat(earliest).isEqualTo("2027-06-15");
		PeriodSchedule complete = PeriodSchedule.open(earliest, terms, today, CALENDAR);
		PeriodSchedule partial = PeriodSchedule.open(earliest.plusDays(1), terms, today, CALENDAR);
		assertThat(complete.period(1).partial()).isFalse();
		assertThat(partial.period(1).partial()).isTrue();
		assertThat(partial.period(1).start()).isEqualTo("2027-06-16");
		assertThat(partial.period(1).cutoff()).isEqualTo("2027-07-12");
		assertThat(partial.period(2).partial()).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = { "2027-06-14", "2027-06-21" })
	void theAccountStartsInTheCurrentPeriodAndNotInTheFuture(String startsOn) {
		assertThatIllegalArgumentException().isThrownBy(() -> PeriodSchedule.open(date(startsOn),
				terms(12, NEXT_BUSINESS_DAY), date("2027-06-20"), CALENDAR));
	}

	@Test
	void anAccountCanStartOnItsCutoff() {
		StatementPeriod period = open("2027-06-14", 12, NEXT_BUSINESS_DAY).period(1);

		assertThat(period.start()).isEqualTo(period.cutoff()).isEqualTo("2027-06-14");
	}

	/** 31 January 2027 is a Sunday, and Monday is a holiday. */
	@Test
	void anAccountCanStartWhileTheCutoffOfThePreviousMonthIsStillPending() {
		PeriodSchedule schedule = open("2027-02-01", 31, NEXT_BUSINESS_DAY);

		assertThat(schedule.period(1).cutoff()).isEqualTo("2027-02-02");
		assertThat(schedule.period(2).cutoff()).isEqualTo("2027-03-01");
	}

	@Test
	void nothingBelongsBeforeTheStart() {
		PeriodSchedule schedule = open("2027-06-14", 12, NEXT_BUSINESS_DAY);

		assertThatIllegalArgumentException().isThrownBy(() -> schedule.periodOf(date("2027-06-13")));
		assertThatIllegalArgumentException().isThrownBy(() -> schedule.period(0));
	}

	// Near the cutoff.

	@ParameterizedTest
	@CsvSource({ "2027-06-09, false", "2027-06-10, true", "2027-06-12, true", "2027-06-14, true", "2027-06-15, false" })
	void theLastThreeBusinessDaysAreNearTheCutoff(LocalDate date, boolean near) {
		assertThat(open("2027-05-20", 12, NEXT_BUSINESS_DAY).period(1).isNearCutoff(date)).isEqualTo(near);
	}

	@Test
	void aShortPeriodIsNearItsCutoffFromTheStart() {
		assertThat(open("2027-06-14", 12, NEXT_BUSINESS_DAY).period(1).nearCutoffFrom()).isEqualTo("2027-06-14");
	}

	// Years without published holidays.

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			PREVIOUS_BUSINESS_DAY | 1  | 2027-12 | true
			# Only the payment is in 2028
			NEXT_BUSINESS_DAY     | 20 | 2027-12 | false
			# Only the cutoff is in 2027, because 1 January 2028 is a Saturday
			PREVIOUS_BUSINESS_DAY | 1  | 2028-01 | false
			NEXT_BUSINESS_DAY     | 15 | 2028-03 | false
			""")
	void datesInAnUnpublishedYearCanChange(CutoffType type, int day, YearMonth month, boolean known) {
		PeriodSchedule schedule = new PeriodSchedule(date("2027-11-20"),
				List.of(new CutoffRule(1, month, terms(day, type))), Map.of(), CALENDAR);

		assertThat(schedule.period(1).calendarKnown()).isEqualTo(known);
	}

	// Confirmed cutoffs.

	@ParameterizedTest(name = "{0}: confirmed on {1}, paid on {2}")
	@CsvSource({ "PREVIOUS_BUSINESS_DAY, 2027-06-10, 2027-07-02", "NEXT_BUSINESS_DAY, 2027-06-11, 2027-07-01",
			"NEXT_BUSINESS_DAY, 2027-06-16, 2027-07-06" })
	void aConfirmedCutoffMovesOnlyItsOwnEnd(CutoffType type, LocalDate cutoff, LocalDate paymentDue) {
		PeriodSchedule estimated = open("2027-05-20", 12, type);

		PeriodSchedule confirmed = estimated.withConfirmedCutoff(1, cutoff, date("2027-06-20"));

		assertThat(estimated.period(1).confirmed()).isFalse();
		assertThat(confirmed.period(1).confirmed()).isTrue();
		assertThat(confirmed.period(1).cutoff()).isEqualTo(cutoff);
		assertThat(confirmed.period(1).paymentDue()).isEqualTo(paymentDue);
		assertThat(confirmed.periodOf(cutoff).number()).isEqualTo(1);
		assertThat(confirmed.periodOf(cutoff.plusDays(1)).number()).isEqualTo(2);
		assertThat(confirmed.period(2).cutoff()).isEqualTo(estimated.period(2).cutoff());
		assertThat(confirmed.period(2).confirmed()).isFalse();
	}

	@Test
	void aConfirmedCutoffCanBeCorrectedOrRemoved() {
		LocalDate today = date("2027-06-20");
		PeriodSchedule estimated = open("2027-05-20", 12, NEXT_BUSINESS_DAY);

		PeriodSchedule corrected = estimated.withConfirmedCutoff(1, date("2027-06-11"), today)
			.withConfirmedCutoff(1, date("2027-06-15"), today);

		assertThat(corrected.period(1).cutoff()).isEqualTo("2027-06-15");
		assertThat(corrected.confirmedCutoffs()).containsOnlyKeys(1);
		assertThat(corrected.withoutConfirmedCutoff(1).period(1)).isEqualTo(estimated.period(1));
	}

	@Test
	void theOpenPeriodCanCloseBeforeItsEstimate() {
		PeriodSchedule schedule = open("2027-05-20", 12, NEXT_BUSINESS_DAY).withConfirmedCutoff(1, date("2027-06-10"),
				date("2027-06-10"));

		assertThat(schedule.periodOf(date("2027-06-11")).number()).isEqualTo(2);
	}

	@Test
	void aCutoffCannotBeInTheFuture() {
		PeriodSchedule schedule = open("2027-05-20", 12, NEXT_BUSINESS_DAY);
		LocalDate cutoff = date("2027-06-10");

		assertThatIllegalArgumentException()
			.isThrownBy(() -> schedule.withConfirmedCutoff(1, cutoff, cutoff.minusDays(1)));
	}

	/** The second period goes from 15 June to 12 July, and the third one ends on 12 August. */
	@ParameterizedTest
	@ValueSource(strings = { "2027-06-14", "2027-08-12" })
	void aCutoffCannotCrossItsNeighbours(String cutoff) {
		PeriodSchedule schedule = open("2027-05-20", 12, NEXT_BUSINESS_DAY);

		assertThatIllegalArgumentException()
			.isThrownBy(() -> schedule.withConfirmedCutoff(2, date(cutoff), date("2027-08-20")));
	}

	@ParameterizedTest
	@ValueSource(strings = { "2027-06-15", "2027-08-11" })
	void aCutoffCanBeNextToItsNeighbours(String cutoff) {
		PeriodSchedule schedule = open("2027-05-20", 12, NEXT_BUSINESS_DAY).withConfirmedCutoff(2, date(cutoff),
				date("2027-08-20"));

		assertThat(schedule.period(2).cutoff()).isEqualTo(cutoff);
	}

	@Test
	void theFirstCutoffCannotBeBeforeTheStart() {
		PeriodSchedule schedule = open("2027-05-20", 12, NEXT_BUSINESS_DAY);

		assertThatIllegalArgumentException()
			.isThrownBy(() -> schedule.withConfirmedCutoff(1, date("2027-05-19"), date("2027-06-20")));
	}

	/** With the first one on 5 July, the estimate of the second one is 12 August, after the third one. */
	@Test
	void aCutoffIsNotRemovedIfItsEstimateNoLongerFits() {
		LocalDate today = date("2027-08-20");
		PeriodSchedule schedule = open("2027-05-20", 12, NEXT_BUSINESS_DAY)
			.withConfirmedCutoff(2, date("2027-07-20"), today)
			.withConfirmedCutoff(3, date("2027-08-11"), today)
			.withConfirmedCutoff(1, date("2027-07-05"), today);

		assertThatIllegalArgumentException().isThrownBy(() -> schedule.withoutConfirmedCutoff(2));
	}

	/** The account changed to day 5 on 10 June, but the bank had already closed on 7 June. */
	@ParameterizedTest
	@CsvSource({ "NEXT_BUSINESS_DAY, 2027-06-07, 2027-06-28, 2027-07-05",
			"PREVIOUS_BUSINESS_DAY, 2027-06-04, 2027-06-25, 2027-07-05" })
	void theNextCutoffsFollowAConfirmedOneInAnotherMonth(CutoffType type, LocalDate cutoff, LocalDate paymentDue,
			LocalDate next) {
		LocalDate today = date("2027-06-10");
		PeriodSchedule estimated = open("2027-05-26", 25, type).withTerms(terms(5, type), today);
		assertThat(estimated.period(1).cutoff()).isEqualTo("2027-07-05");

		PeriodSchedule confirmed = estimated.withConfirmedCutoff(1, cutoff, today);

		assertThat(confirmed.period(1).paymentDue()).isEqualTo(paymentDue);
		assertThat(confirmed.period(2).cutoff()).isEqualTo(next);
		assertThat(confirmed.withoutConfirmedCutoff(1).period(2)).isEqualTo(estimated.period(2));
	}

	/** The account already has day 25, but this period closed on 12 July, with the old day. */
	@ParameterizedTest
	@CsvSource({ "PREVIOUS_BUSINESS_DAY, 2027-07-23", "NEXT_BUSINESS_DAY, 2027-07-26" })
	void theOrderOfConfirmingAndChangingTheTermsDoesNotMatter(CutoffType type, LocalDate next) {
		LocalDate today = date("2027-07-12");
		PeriodSchedule account = open("2027-06-15", 12, type);

		PeriodSchedule changedFirst = account.withTerms(terms(25, type), today).withConfirmedCutoff(1, today, today);
		PeriodSchedule confirmedFirst = account.withConfirmedCutoff(1, today, today).withTerms(terms(25, type), today);

		for (PeriodSchedule schedule : List.of(changedFirst, confirmedFirst)) {
			assertThat(schedule.period(1).paymentDue()).isEqualTo("2027-08-02");
			assertThat(schedule.period(2).cutoff()).isEqualTo(next);
			assertThat(schedule.period(3).cutoff()).isEqualTo("2027-08-25");
		}
	}

	/** Around day 15 of July. Up to a week away it is the same cutoff, paid from its nominal day. */
	@ParameterizedTest
	@CsvSource({ "2027-07-07, 2027-07-27, 2027-07-15", "2027-07-08, 2027-08-04, 2027-08-13",
			"2027-07-22, 2027-08-04, 2027-08-13", "2027-07-23, 2027-08-12, 2027-08-13" })
	void aCutoffFarFromItsDayIsPaidFromItsOwnDate(LocalDate cutoff, LocalDate paymentDue, LocalDate next) {
		PeriodSchedule schedule = open("2027-06-16", 15, PREVIOUS_BUSINESS_DAY).withConfirmedCutoff(1, cutoff,
				date("2027-07-25"));

		assertThat(schedule.period(1).paymentDue()).isEqualTo(paymentDue);
		assertThat(schedule.period(2).cutoff()).isEqualTo(next);
	}

	/** Estimated on 11 June. A cutoff on 5 July is the one of July, whose nominal day is closer. */
	@Test
	void aVeryLateCutoffIsStillPaidLater() {
		StatementPeriod period = open("2027-05-20", 12, PREVIOUS_BUSINESS_DAY)
			.withConfirmedCutoff(1, date("2027-07-05"), date("2027-07-06"))
			.period(1);

		assertThat(period.paymentDue()).isEqualTo("2027-08-02");
	}

	@Test
	void aCutoffCannotBeAfterItsPayment() {
		PeriodSchedule schedule = PeriodSchedule.open(date("2027-05-20"),
				new CutoffTerms(12, PREVIOUS_BUSINESS_DAY, 1), date("2027-05-20"), CALENDAR);

		assertThatIllegalArgumentException()
			.isThrownBy(() -> schedule.withConfirmedCutoff(1, date("2027-06-18"), date("2027-06-20")));
	}

	/** Confirming the first one on 5 July would move the second one to August, after the third one. */
	@Test
	void aCutoffCannotPushAnEstimateOverALaterOne() {
		LocalDate today = date("2027-08-20");
		PeriodSchedule schedule = open("2027-05-20", 12, NEXT_BUSINESS_DAY).withConfirmedCutoff(3, date("2027-08-11"),
				today);

		assertThatIllegalArgumentException()
			.isThrownBy(() -> schedule.withConfirmedCutoff(1, date("2027-07-05"), today));
	}

	/** An account created on 7 February 2028, before knowing that it is a holiday. */
	@Test
	void aHolidayPublishedLaterDoesNotEndAnAccountBeforeItsStart() {
		LocalDate start = date("2028-02-07");
		PeriodSchedule before = open(start.toString(), 7, PREVIOUS_BUSINESS_DAY);

		PeriodSchedule after = new PeriodSchedule(start, before.rules(), Map.of(),
				BusinessCalendar.parse(start.toString()));

		assertThat(after.period(1).cutoff()).isEqualTo(start);
		assertThat(after.periodOf(start).number()).isEqualTo(1);
		assertThat(after.period(2).start()).isEqualTo("2028-02-08");
	}

	// Changes of the terms.

	@ParameterizedTest
	@CsvSource({ "NEXT_BUSINESS_DAY, 2027-07-26", "PREVIOUS_BUSINESS_DAY, 2027-07-23" })
	void newTermsDoNotTouchAPeriodConfirmedToday(CutoffType type, LocalDate next) {
		LocalDate today = date("2027-07-12");
		PeriodSchedule before = open("2027-06-15", 12, type).withConfirmedCutoff(1, today, today);

		PeriodSchedule after = before.withTerms(terms(25, type), today);

		assertThat(after.period(1)).isEqualTo(before.period(1));
		assertThat(after.period(2).cutoff()).isEqualTo(next);
	}

	@Test
	void newTermsWithTheSameDayWaitForTheNextMonthIfTodayIsConfirmed() {
		LocalDate today = date("2027-07-12");
		PeriodSchedule schedule = open("2027-06-15", 12, NEXT_BUSINESS_DAY).withConfirmedCutoff(1, today, today)
			.withTerms(new CutoffTerms(12, NEXT_BUSINESS_DAY, 10), today);

		assertThat(schedule.period(2).cutoff()).isEqualTo("2027-08-12");
		assertThat(schedule.period(2).paymentDue()).isEqualTo("2027-08-23");
	}

	/** Until it is confirmed, the cutoff of today is only an estimate. */
	@Test
	void newTermsOnTheEstimatedCutoffMakeThePeriodLonger() {
		PeriodSchedule schedule = open("2027-06-15", 12, NEXT_BUSINESS_DAY).withTerms(terms(25, NEXT_BUSINESS_DAY),
				date("2027-07-12"));

		assertThat(schedule.period(1).cutoff()).isEqualTo("2027-07-26");
	}

	/** Its first period closed on the Friday or the Monday next to Saturday 12 June. */
	@ParameterizedTest
	@CsvSource({ "PREVIOUS_BUSINESS_DAY, NEXT_BUSINESS_DAY, 2027-06-11, 2027-09-13",
			"NEXT_BUSINESS_DAY, PREVIOUS_BUSINESS_DAY, 2027-06-14, 2027-09-10" })
	void anotherTypeOnlyAppliesFromTheOpenPeriod(CutoffType from, CutoffType to, LocalDate closed, LocalDate later) {
		LocalDate today = date("2027-07-20");
		PeriodSchedule schedule = open("2027-05-20", 12, from)
			.withConfirmedCutoff(1, date("2027-06-10"), today)
			.withTerms(terms(12, to), today)
			.withoutConfirmedCutoff(1);

		assertThat(schedule.period(1).cutoff()).isEqualTo(closed);
		// 12 September 2027 is a Sunday.
		assertThat(schedule.period(4).cutoff()).isEqualTo(later);
	}

	@ParameterizedTest(name = "from day 12 to {0} on {1}, the open period ends on {2} and the next one on {3}")
	@CsvSource({ "25, 2027-07-20, 2027-07-26, 2027-08-25", "5, 2027-07-20, 2027-08-05, 2027-09-06",
			"20, 2027-07-20, 2027-07-20, 2027-08-20", "12, 2027-07-20, 2027-08-12, 2027-09-13" })
	void newTermsKeepTheClosedPeriods(int day, LocalDate today, LocalDate cutoff, LocalDate next) {
		PeriodSchedule before = open("2027-05-20", 12, NEXT_BUSINESS_DAY).withConfirmedCutoff(1, date("2027-06-15"),
				today);

		PeriodSchedule after = before.withTerms(terms(day, NEXT_BUSINESS_DAY), today);

		assertThat(after.period(1)).isEqualTo(before.period(1));
		assertThat(after.period(2)).isEqualTo(before.period(2));
		assertThat(after.periodOf(today).number()).isEqualTo(3);
		assertThat(after.period(3).start()).isEqualTo(before.period(3).start());
		assertThat(after.period(3).cutoff()).isEqualTo(cutoff);
		assertThat(after.period(4).cutoff()).isEqualTo(next);
	}

	@Test
	void theLastChangeInTheSamePeriodWins() {
		LocalDate today = date("2027-07-20");
		PeriodSchedule schedule = open("2027-05-20", 12, NEXT_BUSINESS_DAY)
			.withTerms(terms(25, NEXT_BUSINESS_DAY), today)
			.withTerms(terms(28, PREVIOUS_BUSINESS_DAY), today);

		assertThat(schedule.rules()).extracting(CutoffRule::fromPeriod).containsExactly(1, 3);
		assertThat(schedule.period(3).cutoff()).isEqualTo("2027-07-28");
	}

	@Test
	void changingTheTermsDuringTheFirstPeriodReplacesTheOnlyRule() {
		PeriodSchedule schedule = open("2027-06-15", 12, NEXT_BUSINESS_DAY).withTerms(terms(5, NEXT_BUSINESS_DAY),
				date("2027-06-20"));

		assertThat(schedule.rules()).hasSize(1);
		assertThat(schedule.startsOn()).isEqualTo("2027-06-15");
		assertThat(schedule.period(1).cutoff()).isEqualTo("2027-07-05");
	}

	// What was stored.

	@Test
	void rulesMustBeInOrderAndStartAtTheFirstPeriod() {
		CutoffTerms terms = terms(12, NEXT_BUSINESS_DAY);
		CutoffRule first = new CutoffRule(1, YearMonth.of(2027, 6), terms);
		CutoffRule second = new CutoffRule(2, YearMonth.of(2027, 7), terms);

		for (List<CutoffRule> rules : List.of(List.<CutoffRule>of(), List.of(second), List.of(first, second, second))) {
			assertThatIllegalArgumentException()
				.isThrownBy(() -> new PeriodSchedule(date("2027-06-01"), rules, Map.of(), CALENDAR));
		}
		assertThatIllegalArgumentException().isThrownBy(() -> new CutoffRule(0, YearMonth.of(2027, 6), terms));
	}

	@ParameterizedTest
	@CsvSource({ "0, 20", "32, 20", "12, 0", "12, 61" })
	void impossibleTermsAreRejected(int day, int paymentDays) {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new CutoffTerms(day, NEXT_BUSINESS_DAY, paymentDays));
	}

	@ParameterizedTest
	@CsvSource({ "1, 1", "31, 60" })
	void theLimitsOfTheTermsAreAccepted(int day, int paymentDays) {
		assertThat(new CutoffTerms(day, NEXT_BUSINESS_DAY, paymentDays).paymentDays()).isEqualTo(paymentDays);
	}

	/** Every day, against the period that each schedule gives it. */
	@ParameterizedTest
	@CsvSource({ "2, 2027-07-12", "2, 2027-07-20", "2, 2027-06-20", "1, 2027-06-17", "2, 2027-07-15" })
	void theMovedDaysAreTheOnesInAnotherPeriod(int period, LocalDate cutoff) {
		PeriodSchedule schedule = open("2027-06-01", 15, NEXT_BUSINESS_DAY);
		LocalDate today = date("2027-10-01");
		PeriodSchedule changed = schedule.withConfirmedCutoff(period, cutoff, today);

		List<PeriodSchedule.MovedDays> moved = schedule.movedDays(changed, today);

		for (LocalDate day = date("2027-06-01"); !day.isAfter(today); day = day.plusDays(1)) {
			LocalDate each = day;
			int before = schedule.periodOf(day).number();
			int after = changed.periodOf(day).number();
			assertThat(moved.stream().filter(days -> !each.isBefore(days.first()) && !each.isAfter(days.last())))
				.as(day.toString())
				.hasSize(before == after ? 0 : 1)
				.allSatisfy(days -> assertThat(List.of(days.fromPeriod(), days.toPeriod())).containsExactly(before, after));
		}
		assertThat(moved).allSatisfy(days -> assertThat(days.last()).isBeforeOrEqualTo(today));
	}

	/** Created on its first day. */
	private static PeriodSchedule open(String startsOn, int day, CutoffType type) {
		return PeriodSchedule.open(date(startsOn), terms(day, type), date(startsOn), CALENDAR);
	}

	private static CutoffTerms terms(int day, CutoffType type) {
		return new CutoffTerms(day, type, DAYS_TO_PAY);
	}

	private static LocalDate date(String date) {
		return LocalDate.parse(date);
	}

}
