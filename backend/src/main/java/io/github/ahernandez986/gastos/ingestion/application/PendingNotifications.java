package io.github.ahernandez986.gastos.ingestion.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.CurrentSessions;
import io.github.ahernandez986.gastos.ingestion.domain.PendingNotification;
import io.github.ahernandez986.gastos.ingestion.domain.Status;
import io.github.ahernandez986.gastos.transactions.CompletedMovements;
import io.github.ahernandez986.gastos.transactions.CompletedMovements.CompletedMovement;
import io.github.ahernandez986.gastos.transactions.CompletedMovements.Outcome;
import io.github.ahernandez986.gastos.transactions.CompletedMovements.Rejection;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What the person resolves by hand, because it could not be recorded alone. */
@Service
public class PendingNotifications {

	static final int MAX_LISTED = 100;

	private final CurrentSessions sessions;

	private final IngestionStore notifications;

	private final CompletedMovements movements;

	private final Clock clock;

	PendingNotifications(CurrentSessions sessions, IngestionStore notifications, CompletedMovements movements,
			Clock clock) {
		this.sessions = sessions;
		this.notifications = notifications;
		this.movements = movements;
		this.clock = clock;
	}

	/**
	 * @param count all of them, also the ones that are not in the list
	 * @param knownAmount what the purchases with an amount add up to, without the cancellations
	 * @param latest the newest first
	 */
	public record Pending(int count, int withoutAmount, BigDecimal knownAmount, List<PendingNotification> latest) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Pending";
		}

	}

	/** One of the user, from their session. */
	public record Target(UUID userId, UUID sessionId, UUID notificationId) {
	}

	public enum Result {

		/** Also if it was already resolved in exactly the same way. */
		DONE,

		/** The user has no such notification, or it was resolved long ago. */
		UNKNOWN,

		/** It was resolved in another way, and that does not change. */
		ALREADY_REVIEWED,

		/** See the rejection. It still waits. */
		REJECTED

	}

	/** @param rejection only if it was rejected */
	public record Review(Result result, Rejection rejection) {

		Review(Result result) {
			this(result, null);
		}

	}

	@Transactional(readOnly = true)
	public Pending list(UUID userId, UUID sessionId) {
		sessions.requireOpen(userId, sessionId);
		return notifications.pending(userId, clock.instant().minus(ExpiredNotifications.KEPT), MAX_LISTED);
	}

	/**
	 * The lock of the user makes simultaneous reviews wait, and the identifier of the notification is the one
	 * of the request, so it never records two movements.
	 */
	@Transactional
	public Review complete(Target target, CompletedMovement movement) {
		UUID userId = target.userId();
		UUID id = target.notificationId();
		sessions.requireOpenAndLockUser(userId, target.sessionId());
		Status status = notifications.statusOf(userId, id).orElse(null);
		if (status == null) {
			return new Review(Result.UNKNOWN);
		}
		if (status != Status.PENDING) {
			return new Review(status == Status.RECORDED && movements.isRecorded(userId, id, movement) ? Result.DONE
					: Result.ALREADY_REVIEWED);
		}
		Outcome outcome = movements.record(userId, id, movement,
				notifications.merchantOf(userId, id).orElse(null));
		if (outcome.rejection() != null) {
			return new Review(Result.REJECTED, outcome.rejection());
		}
		notifications.resolve(userId, id, Status.RECORDED, outcome.transactionId());
		return new Review(Result.DONE);
	}

	@Transactional
	public Review discard(Target target) {
		sessions.requireOpenAndLockUser(target.userId(), target.sessionId());
		Status status = notifications.statusOf(target.userId(), target.notificationId()).orElse(null);
		if (status == null) {
			return new Review(Result.UNKNOWN);
		}
		if (status == Status.PENDING) {
			notifications.resolve(target.userId(), target.notificationId(), Status.DISCARDED, null);
		}
		return new Review(status == Status.RECORDED ? Result.ALREADY_REVIEWED : Result.DONE);
	}

}
