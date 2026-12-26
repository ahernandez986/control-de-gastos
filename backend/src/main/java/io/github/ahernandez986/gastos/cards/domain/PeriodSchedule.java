package io.github.ahernandez986.gastos.cards.domain;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Every period of an account, calculated from its rules and its confirmed cutoffs. Nothing
 * calculated is stored (docs/adr/0014-periodos-calculados.md). Each change returns another schedule.
 */
public final class PeriodSchedule {

	/** Charges take up to 3 days, so later purchases may belong to the next period. */
	private static final int BUSINESS_DAYS_NEAR_CUTOFF = 3;

	private final LocalDate startsOn;

	/** By their first period, which is 1 in the first rule. */
	private final List<CutoffRule> rules;

	private final TreeMap<Integer, LocalDate> confirmedCutoffs;

	private final BusinessCalendar calendar;

	/** Days, both included, that are in another period after a change. */
	public record MovedDays(LocalDate first, LocalDate last, int fromPeriod, int toPeriod) {
	}

	/** From what was stored. */
	public PeriodSchedule(LocalDate startsOn, List<CutoffRule> rules, Map<Integer, LocalDate> confirmedCutoffs,
			BusinessCalendar calendar) {
		if (rules.isEmpty() || rules.getFirst().fromPeriod() != 1) {
			throw new IllegalArgumentException("The first rule must start at the first period");
		}
		for (int i = 1; i < rules.size(); i++) {
			if (rules.get(i).fromPeriod() <= rules.get(i - 1).fromPeriod()) {
				throw new IllegalArgumentException("The rules are not in order");
			}
		}
		this.startsOn = startsOn;
		this.rules = List.copyOf(rules);
		this.confirmedCutoffs = new TreeMap<>(confirmedCutoffs);
		this.calendar = calendar;
	}

	/**
	 * For a new account.
	 * @param startsOn from {@link #earliestStart} to today
	 */
	public static PeriodSchedule open(LocalDate startsOn, CutoffTerms terms, LocalDate today,
			BusinessCalendar calendar) {
		if (startsOn.isAfter(today) || startsOn.isBefore(earliestStart(terms, today, calendar))) {
			throw new IllegalArgumentException("The account must start in the current period, and not after today");
		}
		CutoffRule rule = new CutoffRule(1, terms.firstMonthClosingFrom(startsOn, calendar), terms);
		return new PeriodSchedule(startsOn, List.of(rule), Map.of(), calendar);
	}

	/** The first day of the period that is open today, for an account that does not exist yet. */
	public static LocalDate earliestStart(CutoffTerms terms, LocalDate today, BusinessCalendar calendar) {
		YearMonth current = terms.firstMonthClosingFrom(today, calendar);
		return terms.cutoff(current.minusMonths(1), calendar).plusDays(1);
	}

	public LocalDate startsOn() {
		return startsOn;
	}

	public List<CutoffRule> rules() {
		return rules;
	}

	public Map<Integer, LocalDate> confirmedCutoffs() {
		return Map.copyOf(confirmedCutoffs);
	}

	public StatementPeriod period(int number) {
		CutoffRule rule = ruleOf(number);
		LocalDate start = startOf(number);
		LocalDate cutoff = cutoffOf(number);
		LocalDate nominal = confirmedCutoffs.containsKey(number) ? rule.terms().nominalOf(cutoff)
				: rule.terms().nominalCutoff(monthOf(number));
		LocalDate paymentDue = rule.terms().paymentDue(nominal, cutoff, calendar);
		boolean calendarKnown = Stream.of(nominal, cutoff, paymentDue)
			.allMatch(date -> calendar.covers(date.getYear()));
		return new StatementPeriod(number, start, cutoff, paymentDue, nearCutoffFrom(start, cutoff),
				confirmedCutoffs.containsKey(number), number == 1 && isPartial(rule), calendarKnown);
	}

	/** @throws IllegalArgumentException if the account had not started */
	public StatementPeriod periodOf(LocalDate date) {
		if (date.isBefore(startsOn)) {
			throw new IllegalArgumentException("The account had not started");
		}
		int number = 1;
		while (cutoffOf(number).isBefore(date)) {
			number++;
		}
		return period(number);
	}

	/** The closed periods whose payment date has not passed, the first one to pay first. */
	public List<StatementPeriod> unpaidOn(LocalDate today) {
		return IntStream.range(1, periodOf(today).number())
			.mapToObj(this::period)
			.filter(period -> !period.paymentDue().isBefore(today))
			.sorted(Comparator.comparing(StatementPeriod::paymentDue).thenComparing(StatementPeriod::number))
			.toList();
	}

	/**
	 * Closed periods keep their dates. The open one ends on the first cutoff of the new terms that
	 * is today or later. A period whose confirmed cutoff is today is already closed.
	 */
	public PeriodSchedule withTerms(CutoffTerms terms, LocalDate today) {
		int current = periodOf(today).number();
		boolean closesToday = confirmedCutoffs.containsKey(current);
		int open = closesToday ? current + 1 : current;
		LocalDate from = closesToday ? today.plusDays(1) : today;
		List<CutoffRule> changed = new ArrayList<>(rules.stream().filter(rule -> rule.fromPeriod() < open).toList());
		changed.add(new CutoffRule(open, terms.firstMonthClosingFrom(from, calendar), terms));
		return new PeriodSchedule(startsOn, changed, confirmedCutoffs, calendar);
	}

	/**
	 * Sets or corrects the cutoff that the bank statement shows. The numbers of the periods stay, and
	 * the next cutoffs are estimated from this one.
	 */
	public PeriodSchedule withConfirmedCutoff(int number, LocalDate cutoff, LocalDate today) {
		if (cutoff.isAfter(today)) {
			throw new IllegalArgumentException("A cutoff in the future cannot be confirmed");
		}
		Map<Integer, LocalDate> changed = new TreeMap<>(confirmedCutoffs);
		changed.remove(number);
		if (!cutoff.isBefore(new PeriodSchedule(startsOn, rules, changed, calendar).cutoffOf(number + 1))) {
			throw new IllegalArgumentException("The cutoff must be before the next one");
		}
		changed.put(number, cutoff);
		return withCutoffs(changed);
	}

	/** Goes back to the estimated cutoff. */
	public PeriodSchedule withoutConfirmedCutoff(int number) {
		Map<Integer, LocalDate> changed = new TreeMap<>(confirmedCutoffs);
		changed.remove(number);
		return withCutoffs(changed);
	}

	private PeriodSchedule withCutoffs(Map<Integer, LocalDate> cutoffs) {
		PeriodSchedule changed = new PeriodSchedule(startsOn, rules, cutoffs, calendar);
		// The cutoffs of a rule or a confirmation do not move with the ones before them.
		int last = cutoffs.keySet().stream().reduce(rules.getLast().fromPeriod(), Math::max);
		for (int number = 1; number <= last; number++) {
			StatementPeriod period = changed.period(number);
			if (period.cutoff().isBefore(period.start()) || !period.paymentDue().isAfter(period.cutoff())) {
				throw new IllegalArgumentException("The cutoff must be after the previous one, and before its payment");
			}
		}
		return changed;
	}

	/** The days until that one that are in another period in the changed schedule, in order. */
	public List<MovedDays> movedDays(PeriodSchedule changed, LocalDate until) {
		List<MovedDays> moved = new ArrayList<>();
		LocalDate first = startsOn;
		while (!first.isAfter(until)) {
			StatementPeriod before = periodOf(first);
			StatementPeriod after = changed.periodOf(first);
			LocalDate last = Stream.of(before.cutoff(), after.cutoff(), until).min(LocalDate::compareTo).orElseThrow();
			if (before.number() != after.number()) {
				moved.add(new MovedDays(first, last, before.number(), after.number()));
			}
			first = last.plusDays(1);
		}
		return moved;
	}

	/** Of an estimated cutoff. Counts from the last confirmed one, or from the rule if it is newer. */
	private YearMonth monthOf(int number) {
		CutoffRule rule = ruleOf(number);
		Map.Entry<Integer, LocalDate> confirmed = confirmedCutoffs.lowerEntry(number);
		if (confirmed == null || confirmed.getKey() < rule.fromPeriod()) {
			return rule.firstMonth().plusMonths(number - rule.fromPeriod());
		}
		return rule.terms().firstMonthAfter(confirmed.getValue()).plusMonths(number - confirmed.getKey() - 1);
	}

	private CutoffRule ruleOf(int number) {
		if (number < 1) {
			throw new IllegalArgumentException("Periods start at 1");
		}
		return rules.reversed().stream().filter(rule -> rule.fromPeriod() <= number).findFirst().orElseThrow();
	}

	private LocalDate startOf(int number) {
		return number == 1 ? startsOn : cutoffOf(number - 1).plusDays(1);
	}

	private LocalDate cutoffOf(int number) {
		LocalDate confirmed = confirmedCutoffs.get(number);
		if (confirmed != null) {
			return confirmed;
		}
		LocalDate estimated = ruleOf(number).terms().cutoff(monthOf(number), calendar);
		// A holiday published after creating the account can move its first cutoff before its start.
		return number == 1 && estimated.isBefore(startsOn) ? startsOn : estimated;
	}

	private boolean isPartial(CutoffRule rule) {
		LocalDate previousCutoff = rule.terms().cutoff(rule.firstMonth().minusMonths(1), calendar);
		return startsOn.isAfter(previousCutoff.plusDays(1));
	}

	private LocalDate nearCutoffFrom(LocalDate start, LocalDate cutoff) {
		LocalDate from = calendar.sameOrPrevious(cutoff);
		for (int i = 1; i < BUSINESS_DAYS_NEAR_CUTOFF; i++) {
			from = calendar.sameOrPrevious(from.minusDays(1));
		}
		return from.isBefore(start) ? start : from;
	}

}
