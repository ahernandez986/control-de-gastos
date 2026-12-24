package io.github.ahernandez986.gastos.cards.application;

import io.github.ahernandez986.gastos.auth.UserDeletedEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Deletes what this module keeps about a user who no longer exists (docs/adr/0011). */
@Component
class DeletedUsers {

	private final CreditAccountStore accounts;

	DeletedUsers(CreditAccountStore accounts) {
		this.accounts = accounts;
	}

	/** It can arrive twice. */
	@ApplicationModuleListener
	void on(UserDeletedEvent event) {
		accounts.deleteAll(event.userId());
	}

}
