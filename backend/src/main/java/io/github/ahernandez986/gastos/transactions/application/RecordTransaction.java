package io.github.ahernandez986.gastos.transactions.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.CurrentSessions;
import io.github.ahernandez986.gastos.transactions.application.TransactionConflictException.Reason;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import io.github.ahernandez986.gastos.transactions.domain.CategoryChoice;
import io.github.ahernandez986.gastos.transactions.domain.Kind;
import io.github.ahernandez986.gastos.transactions.domain.Movement;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records a purchase or a refund of the authenticated user. Every date is the one of Mexico City. */
@Service
public class RecordTransaction {

	/** Nobody makes so many by hand, and it keeps anyone from filling the database. */
	private static final int MAX_PER_DAY = 200;

	/** In total, with the ones it started with: a demo can touch two days, and anyone can start one. */
	private static final int MAX_IN_DEMO = 200;

	private final CurrentSessions sessions;

	private final MovementRules rules;

	private final RefundRules refunds;

	private final TransactionStore transactions;

	private final Clock clock;

	RecordTransaction(CurrentSessions sessions, MovementRules rules, RefundRules refunds,
			TransactionStore transactions, Clock clock) {
		this.sessions = sessions;
		this.rules = rules;
		this.refunds = refunds;
		this.transactions = transactions;
		this.clock = clock;
	}

	/**
	 * @param periodNumber the period of the account that it counts in
	 * @param created false if the same request had already recorded it
	 */
	public record Recorded(Stored transaction, int periodNumber, boolean created) {
	}

	/**
	 * @param bankMerchant how the bank wrote the merchant, or null if it did not
	 * @param categoryByPerson false if the category was inherited from another purchase
	 */
	record Origin(String bankMerchant, boolean categoryByPerson) {

		static final Origin BY_HAND = new Origin(null, true);

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Origin";
		}

	}

	/**
	 * The lock of the user makes simultaneous requests wait, so the same one never records two transactions,
	 * and nobody deletes the account or the card meanwhile.
	 * @throws AccountNotFoundException if the account or the card is not of the user
	 * @throws TransactionNotFoundException if the purchase of the refund is not of the user
	 * @throws TransactionConflictException if it cannot be recorded in that account now
	 */
	@Transactional
	public Recorded add(UUID userId, UUID sessionId, UUID requestId, Kind kind, Movement movement) {
		kind.check(movement);
		sessions.requireOpenAndLockUser(userId, sessionId);
		return addWithLockedUser(userId, requestId, kind, movement, Origin.BY_HAND);
	}

	/** Without a session, for what arrives without the person. The caller has checked who it is of. */
	Recorded addWithLockedUser(UUID userId, UUID requestId, Kind kind, Movement movement, Origin origin) {
		Optional<Stored> existing = transactions.findByRequest(userId, requestId);
		// Before the other checks: the account may have changed since the first attempt.
		if (existing.isPresent()) {
			if (!existing.get().kind().equals(kind) || !existing.get().movement().equals(movement)) {
				throw new TransactionConflictException(Reason.ALREADY_CREATED);
			}
			return new Recorded(existing.get(), rules.periodNumberOf(userId, existing.get()), false);
		}
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, MovementRules.ZONE);
		int period = rules.check(userId, movement, today, false);
		Stored purchase = refunds.purchaseOf(userId, kind);
		refunds.checkNew(userId, purchase, movement);
		if (sessions.isDemo(userId) && transactions.count(userId) >= MAX_IN_DEMO) {
			throw new TransactionConflictException(Reason.DEMO_LIMIT_REACHED);
		}
		if (transactions.countSince(userId, today.atStartOfDay(MovementRules.ZONE).toInstant()) >= MAX_PER_DAY) {
			throw new TransactionConflictException(Reason.DAILY_LIMIT_REACHED);
		}
		Stored recorded = new Stored(UUID.randomUUID(), 1, kind, movement,
				purchase == null ? movement.category() : purchase.category(), null, null, now, false,
				CategoryChoice.ofNew(movement, origin.bankMerchant(), origin.categoryByPerson(), now));
		transactions.add(userId, requestId, recorded);
		return new Recorded(recorded, period, true);
	}

}
