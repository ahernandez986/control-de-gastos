package io.github.ahernandez986.gastos.transactions.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.CurrentSessions;
import io.github.ahernandez986.gastos.installments.InstallmentPlan;
import io.github.ahernandez986.gastos.transactions.application.TransactionConflictException.Reason;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import io.github.ahernandez986.gastos.transactions.application.TransactionViews.Detail;
import io.github.ahernandez986.gastos.transactions.domain.FieldChange;
import io.github.ahernandez986.gastos.transactions.domain.InvalidMovementException;
import io.github.ahernandez986.gastos.transactions.domain.Kind;
import io.github.ahernandez986.gastos.transactions.domain.Movement;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Edits and deletions of the authenticated user. Each one says which version the person saw, and the
 * lock of the user makes the others wait, so two of them never overwrite each other. A transaction of
 * another user is the same as one that does not exist.
 */
@Service
public class TransactionEdits {

	/** The owner decided it. It also keeps anyone from filling the database with history. */
	private static final int MAX_PER_DAY = 15;

	private final CurrentSessions sessions;

	private final MovementRules rules;

	private final RefundRules refunds;

	private final TransactionStore transactions;

	private final TransactionViews views;

	private final Clock clock;

	TransactionEdits(CurrentSessions sessions, MovementRules rules, RefundRules refunds,
			TransactionStore transactions, TransactionViews views, Clock clock) {
		this.sessions = sessions;
		this.rules = rules;
		this.refunds = refunds;
		this.transactions = transactions;
		this.views = views;
		this.clock = clock;
	}

	/** Who asks for a change, of which transaction, and the version that they saw. */
	public record Target(UUID userId, UUID sessionId, UUID id, int version) {
	}

	/**
	 * @throws TransactionNotFoundException if it is not of the user
	 * @throws AccountNotFoundException if the new account or card is not of the user
	 * @throws TransactionConflictException if it changed since that version, or it cannot be edited like that
	 */
	@Transactional
	public Detail edit(Target target, Movement edited) {
		Stored stored = lockToChange(target);
		stored.kind().check(edited);
		UUID userId = target.userId();
		List<FieldChange> changes = stored.movement().changesTo(edited);
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, MovementRules.ZONE);
		if (changes.isEmpty()) {
			return views.detail(userId, stored, today);
		}
		boolean sameAccount = stored.movement().accountId().equals(edited.accountId());
		rules.check(userId, edited, today, sameAccount);
		refunds.checkEdit(userId, stored, edited);
		requirePossible(edited, stored.installments());
		if (transactions.countEditsSince(userId,
				today.atStartOfDay(MovementRules.ZONE).toInstant()) >= MAX_PER_DAY) {
			throw new TransactionConflictException(Reason.DAILY_EDIT_LIMIT_REACHED);
		}
		// Another day or another account has another period, so nobody chose this one for it.
		Stored changed = new Stored(stored.id(), stored.version() + 1, stored.kind(), edited,
				stored.kind().linked() ? stored.category() : edited.category(),
				sameAccount && stored.movement().date().equals(edited.date()) ? stored.movedToPeriod() : null,
				stored.installments(), stored.createdAt(), false, stored.choice().after(changes, edited, now));
		transactions.update(userId, changed, changes, now);
		return views.detail(userId, changed, today);
	}

	/**
	 * To the period after the one of its date, or back. It is not an edit: it changes no value, so it has no
	 * history and does not count for the maximum of the day.
	 * @throws TransactionConflictException if it changed since that version, or it is not near a confirmed cutoff
	 */
	@Transactional
	public Detail move(Target target, boolean moved) {
		Stored stored = lockToChange(target);
		UUID userId = target.userId();
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, MovementRules.ZONE);
		if (moved == (stored.movedToPeriod() != null)) {
			return views.detail(userId, stored, today);
		}
		Integer next = moved ? rules.nextPeriodOf(userId, stored.movement()) : null;
		if (moved && next == null) {
			throw new TransactionConflictException(Reason.NOT_NEAR_CONFIRMED_CUTOFF);
		}
		Stored changed = new Stored(stored.id(), stored.version() + 1, stored.kind(), stored.movement(),
				stored.category(), next, stored.installments(), stored.createdAt(), false, stored.choice());
		transactions.update(userId, changed, List.of(), now);
		return views.detail(userId, changed, today);
	}

	/**
	 * Spreads a purchase over months, or takes it back to a single payment. Like a move, it is not an edit.
	 * @param months null for a single payment
	 * @throws InvalidMovementException if there is no such term, or it is a refund
	 * @throws TransactionConflictException if it changed since that version, or its amount is too small
	 */
	@Transactional
	public Detail spread(Target target, Integer months) {
		InvalidMovementException.require(months == null || InstallmentPlan.TERMS.contains(months));
		Stored stored = lockToChange(target);
		InvalidMovementException.require(stored.kind().type() == Kind.Type.PURCHASE);
		UUID userId = target.userId();
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, MovementRules.ZONE);
		if (Objects.equals(months, stored.installments())) {
			return views.detail(userId, stored, today);
		}
		requirePossible(stored.movement(), months);
		Stored changed = new Stored(stored.id(), stored.version() + 1, stored.kind(), stored.movement(),
				stored.category(), stored.movedToPeriod(), months, stored.createdAt(), false, stored.choice());
		transactions.update(userId, changed, List.of(), now);
		return views.detail(userId, changed, today);
	}

	private static void requirePossible(Movement movement, Integer months) {
		if (months != null && !InstallmentPlan.isPossible(movement.amount(), months)) {
			throw new TransactionConflictException(Reason.INSTALLMENTS_TOO_SMALL);
		}
	}

	/**
	 * For good, with its history.
	 * @throws TransactionConflictException if it changed since that version, or it is a purchase with refunds
	 */
	@Transactional
	public void delete(Target target) {
		Stored stored = lock(target);
		refunds.checkDeletion(target.userId(), stored);
		transactions.delete(target.userId(), stored.id());
	}

	/** A cancelled purchase can only be seen or deleted. */
	private Stored lockToChange(Target target) {
		Stored stored = lock(target);
		if (stored.cancelled()) {
			throw new TransactionConflictException(Reason.PURCHASE_CANCELLED);
		}
		return stored;
	}

	private Stored lock(Target target) {
		sessions.requireOpenAndLockUser(target.userId(), target.sessionId());
		Stored stored = transactions.find(target.userId(), target.id()).orElseThrow(TransactionNotFoundException::new);
		if (stored.version() != target.version()) {
			throw new TransactionConflictException(Reason.CHANGED);
		}
		return stored;
	}

}
