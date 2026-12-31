package io.github.ahernandez986.gastos.ingestion.application;

import io.github.ahernandez986.gastos.auth.UserDeletedEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Deletes what this module keeps about a user who no longer exists (docs/adr/0011). */
@Component
class NotificationsOfDeletedUsers {

	private final IngestionStore notifications;

	NotificationsOfDeletedUsers(IngestionStore notifications) {
		this.notifications = notifications;
	}

	/** It can arrive twice. */
	@ApplicationModuleListener
	void on(UserDeletedEvent event) {
		notifications.deleteAll(event.userId());
	}

}
