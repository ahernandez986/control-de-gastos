package io.github.ahernandez986.gastos.cards.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What a person says about an account. Only its start date depends on the day, so
 * {@link PeriodSchedule#open} checks it.
 *
 * @param notificationEnding only in Banorte, whose notifications show the account
 * @param spendingLimit null if the person set none
 */
public record NewAccount(Bank bank, Alias alias, String notificationEnding, CutoffTerms terms,
		BigDecimal spendingLimit, LocalDate startsOn, List<NewCard> cards) {

	/** Also counts the inactive ones. */
	static final int MAX_CARDS = 20;

	private static final Comparator<BigDecimal> LIMITS = Comparator.nullsFirst(Comparator.naturalOrder());

	private static final BigDecimal MAX_LIMIT = new BigDecimal("9999999999.99");

	public NewAccount {
		InvalidAccountException.require(bank != null && alias != null && terms != null && startsOn != null
				&& cards != null && cards.size() <= MAX_CARDS);
		InvalidAccountException.require(spendingLimit == null || spendingLimit.signum() > 0
				&& spendingLimit.scale() == 2 && spendingLimit.compareTo(MAX_LIMIT) <= 0);
		InvalidAccountException.require(switch (bank) {
			// The only way to know the account of a notification.
			case BANAMEX -> notificationEnding == null && !cards.isEmpty();
			case BANORTE -> bank.isEnding(notificationEnding);
		});
		InvalidAccountException.require(cards.stream().allMatch(card -> bank.isEnding(card.ending())));
		cards = List.copyOf(cards);
		InvalidAccountException.require(endings(cards).size() == cards.size());
	}

	/** Whether both say the same. The order of the cards does not matter. */
	public boolean isSameAs(NewAccount other) {
		return bank == other.bank && alias.equals(other.alias)
				&& Objects.equals(notificationEnding, other.notificationEnding) && terms.equals(other.terms)
				&& Objects.compare(spendingLimit, other.spendingLimit, LIMITS) == 0 && startsOn.equals(other.startsOn)
				&& Set.copyOf(cards).equals(Set.copyOf(other.cards));
	}

	private static Set<String> endings(List<NewCard> cards) {
		return cards.stream().map(NewCard::ending).collect(Collectors.toSet());
	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "NewAccount";
	}

}
