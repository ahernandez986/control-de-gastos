package io.github.ahernandez986.gastos.ingestion.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * What waits for the person, with what was recognized. Any of it can be null.
 *
 * @param operatedAt in Mexico City, as the bank wrote it
 * @param text only if the person needs it to complete it, and never after its 30 days
 */
public record PendingNotification(UUID id, Source source, Reason reason, String ending, String merchant,
		BigDecimal amount, LocalDateTime operatedAt, String text, Instant receivedAt) {

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "PendingNotification";
	}

}
