package io.github.ahernandez986.gastos.ingestion.application;

import java.time.Duration;

/** The user has no more notifications today, and this one was not stored. */
public class DailyLimitException extends RuntimeException {

	private final transient Duration retryAfter;

	/** Without a stack trace, because an attack would create many. */
	DailyLimitException(Duration retryAfter) {
		super("Too many notifications today", null, false, false);
		this.retryAfter = retryAfter;
	}

	/** Until the next day in Mexico City. */
	public Duration retryAfter() {
		return retryAfter;
	}

}
