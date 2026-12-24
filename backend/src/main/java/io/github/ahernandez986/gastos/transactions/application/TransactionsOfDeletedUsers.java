package io.github.ahernandez986.gastos.transactions.application;

import io.github.ahernandez986.gastos.auth.UserDeletedEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Deletes what this module keeps about a user who no longer exists (docs/adr/0011). */
@Component
class TransactionsOfDeletedUsers {

	private final TransactionStore transactions;

	TransactionsOfDeletedUsers(TransactionStore transactions) {
		this.transactions = transactions;
	}

	/** It can arrive twice. */
	@ApplicationModuleListener
	void on(UserDeletedEvent event) {
		transactions.deleteAll(event.userId());
	}

}
