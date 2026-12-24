package io.github.ahernandez986.gastos.transactions.application;

import java.util.Set;
import java.util.UUID;

import io.github.ahernandez986.gastos.cards.TransactionHistory;
import org.springframework.stereotype.Component;

/** Nobody can record a transaction yet. The task that stores them (3.5) must look for them here. */
@Component
class RecordedTransactions implements TransactionHistory {

	@Override
	public Set<UUID> accountsAndCardsOf(UUID userId) {
		return Set.of();
	}

}
