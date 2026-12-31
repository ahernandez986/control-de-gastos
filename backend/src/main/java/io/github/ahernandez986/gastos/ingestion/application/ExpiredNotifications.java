package io.github.ahernandez986.gastos.ingestion.application;

import java.time.Duration;
import java.time.Instant;

import io.github.ahernandez986.gastos.auth.ExpiredModuleData;
import org.springframework.stereotype.Component;

/** The text of a notification lasts 30 days, as the privacy notice says. */
@Component
class ExpiredNotifications implements ExpiredModuleData {

	private static final Duration KEPT = Duration.ofDays(30);

	private final IngestionStore notifications;

	ExpiredNotifications(IngestionStore notifications) {
		this.notifications = notifications;
	}

	@Override
	public int purge(Instant now, int maximum) {
		return notifications.purge(now.minus(KEPT), maximum);
	}

}
