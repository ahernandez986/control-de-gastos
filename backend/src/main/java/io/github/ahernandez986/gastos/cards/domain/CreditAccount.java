package io.github.ahernandez986.gastos.cards.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * An account of a bank, with the cards that share its cutoff.
 *
 * @param notificationEnding only in Banorte
 * @param spendingLimit null if the person set none
 */
public record CreditAccount(UUID id, Bank bank, Alias alias, String notificationEnding, BigDecimal spendingLimit,
		PeriodSchedule schedule, List<Card> cards) {

	/** @param alias null if the person gave it none */
	public record Card(UUID id, String ending, CardType type, Alias alias) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Card";
		}

	}

	public CreditAccount {
		cards = List.copyOf(cards);
	}

	/** The newest ones. */
	public CutoffTerms terms() {
		return schedule.rules().getLast().terms();
	}

	/** Whether that request asked for the account as it is now. */
	public boolean comesFrom(NewAccount request) {
		return request.isSameAs(new NewAccount(bank, alias, notificationEnding, terms(), spendingLimit,
				schedule.startsOn(), cards.stream().map(card -> new NewCard(card.ending(), card.type(), card.alias())).toList()));
	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "CreditAccount";
	}

}
