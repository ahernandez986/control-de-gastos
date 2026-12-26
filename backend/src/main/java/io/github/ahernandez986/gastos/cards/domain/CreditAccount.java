package io.github.ahernandez986.gastos.cards.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import io.github.ahernandez986.gastos.cards.domain.InvalidAccountException.Reason;

/**
 * An account of a bank, with the cards that share its cutoff. Each change returns another one, with the
 * next version.
 *
 * @param version grows with every change of the account or its cards
 * @param notificationEnding only in Banorte
 * @param spendingLimit null if the person set none
 */
public record CreditAccount(UUID id, int version, Bank bank, Alias alias, String notificationEnding,
		BigDecimal spendingLimit, PeriodSchedule schedule, boolean archived, List<Card> cards) {

	/**
	 * @param alias null if the person gave it none
	 * @param active false if it was replaced or is no longer used
	 */
	public record Card(UUID id, String ending, CardType type, Alias alias, boolean active) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Card";
		}

	}

	public CreditAccount {
		cards = List.copyOf(cards);
	}

	/** One that was just created. */
	public static CreditAccount open(NewAccount request, LocalDate today, BusinessCalendar calendar) {
		return new CreditAccount(UUID.randomUUID(), 1, request.bank(), request.alias(), request.notificationEnding(),
				request.spendingLimit(), PeriodSchedule.open(request.startsOn(), request.terms(), today, calendar), false,
				request.cards()
					.stream()
					.map(card -> new Card(UUID.randomUUID(), card.ending(), card.type(), card.alias(), true))
					.toList());
	}

	/** The newest ones. */
	public CutoffTerms terms() {
		return schedule.rules().getLast().terms();
	}

	/** Whether that request asked for the account as it is now. */
	public boolean comesFrom(NewAccount request) {
		return request.isSameAs(asRequest());
	}

	/** With the same terms, the periods stay as they are. Otherwise only the closed ones do. */
	public CreditAccount withDetails(Alias alias, String notificationEnding, BigDecimal spendingLimit,
			CutoffTerms terms, LocalDate today) {
		return next(alias, notificationEnding, spendingLimit, scheduleWith(terms, today), archived, cards);
	}

	public PeriodSchedule scheduleWith(CutoffTerms terms, LocalDate today) {
		return terms.equals(terms()) ? schedule : schedule.withTerms(terms, today);
	}

	public CreditAccount withSchedule(PeriodSchedule changed) {
		return next(alias, notificationEnding, spendingLimit, changed, archived, cards);
	}

	public CreditAccount withArchived(boolean archived) {
		return next(alias, notificationEnding, spendingLimit, schedule, archived, cards);
	}

	/** @param replaced a card to deactivate at the same time, or null */
	public CreditAccount withCard(Card card, UUID replaced) {
		if (cards.size() >= NewAccount.MAX_CARDS) {
			throw new InvalidAccountException(Reason.CARD_LIMIT_REACHED);
		}
		Stream<Card> current = cards.stream()
			.map(old -> old.id().equals(replaced) ? new Card(old.id(), old.ending(), old.type(), old.alias(), false)
					: old);
		return withCards(Stream.concat(current, Stream.of(card)).toList());
	}

	/** Puts the card in the place of the one with its identifier. */
	public CreditAccount withChangedCard(Card changed) {
		return withCards(cards.stream().map(card -> card.id().equals(changed.id()) ? changed : card).toList());
	}

	public CreditAccount withoutCard(UUID cardId) {
		return withCards(cards.stream().filter(card -> !card.id().equals(cardId)).toList());
	}

	private CreditAccount withCards(List<Card> cards) {
		if (cards.stream().map(Card::ending).distinct().count() < cards.size()) {
			throw new InvalidAccountException(Reason.ENDING_TAKEN);
		}
		// The only way to know the account of a notification.
		if (bank == Bank.BANAMEX && cards.stream().noneMatch(Card::active)) {
			throw new InvalidAccountException(Reason.LAST_ACTIVE_CARD);
		}
		return next(alias, notificationEnding, spendingLimit, schedule, archived, cards);
	}

	private CreditAccount next(Alias alias, String notificationEnding, BigDecimal spendingLimit,
			PeriodSchedule schedule, boolean archived, List<Card> cards) {
		CreditAccount next = new CreditAccount(id, version + 1, bank, alias, notificationEnding, spendingLimit, schedule,
				archived, cards);
		// The same rules as when it was created.
		next.asRequest();
		return next;
	}

	private NewAccount asRequest() {
		return new NewAccount(bank, alias, notificationEnding, terms(), spendingLimit, schedule.startsOn(),
				cards.stream().map(card -> new NewCard(card.ending(), card.type(), card.alias())).toList());
	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "CreditAccount";
	}

}
