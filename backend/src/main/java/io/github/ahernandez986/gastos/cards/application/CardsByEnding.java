package io.github.ahernandez986.gastos.cards.application;

import java.util.List;
import java.util.UUID;

import io.github.ahernandez986.gastos.cards.NotificationCards;
import io.github.ahernandez986.gastos.cards.domain.Bank;
import org.springframework.stereotype.Component;

@Component
class CardsByEnding implements NotificationCards {

	private final CreditAccountStore accounts;

	CardsByEnding(CreditAccountStore accounts) {
		this.accounts = accounts;
	}

	/** A user has few accounts, so all of them are read. */
	@Override
	public List<RegisteredCard> withBanamexEnding(UUID userId, String ending) {
		return accounts.findAll(userId)
			.stream()
			.filter(account -> account.bank() == Bank.BANAMEX)
			.flatMap(account -> account.cards()
				.stream()
				.filter(card -> card.ending().equals(ending))
				.map(card -> new RegisteredCard(account.id(), card.id(), card.active(), account.archived())))
			.toList();
	}

	@Override
	public List<RegisteredCard> withBanorteEnding(UUID userId, String ending) {
		return accounts.findAll(userId)
			.stream()
			.filter(account -> account.bank() == Bank.BANORTE && account.notificationEnding().equals(ending))
			.map(account -> new RegisteredCard(account.id(), null, true, account.archived()))
			.toList();
	}

}
