package io.github.ahernandez986.gastos.transactions.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.CurrentSessions;
import io.github.ahernandez986.gastos.transactions.application.TransactionConflictException.Reason;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import io.github.ahernandez986.gastos.transactions.application.TransactionViews.Detail;
import io.github.ahernandez986.gastos.transactions.domain.FieldChange;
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
	private static final int MAX_PER_DAY = 5;

	private final CurrentSessions sessions;

	private final MovementRules rules;

	private final TransactionStore transactions;

	private final Clock clock;

	TransactionEdits(CurrentSessions sessions, MovementRules rules, TransactionStore transactions, Clock clock) {
		this.sessions = sessions;
		this.rules = rules;
		this.transactions = transactions;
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
		Stored stored = lock(target);
		UUID userId = target.userId();
		List<FieldChange> changes = stored.movement().changesTo(edited);
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, MovementRules.ZONE);
		if (changes.isEmpty()) {
			return detail(userId, stored, today);
		}
		boolean sameAccount = stored.movement().accountId().equals(edited.accountId());
		rules.check(userId, edited, today, sameAccount);
		if (transactions.countEditsSince(userId,
				today.atStartOfDay(MovementRules.ZONE).toInstant()) >= MAX_PER_DAY) {
			throw new TransactionConflictException(Reason.DAILY_EDIT_LIMIT_REACHED);
		}
		Stored changed = new Stored(stored.id(), stored.version() + 1, edited, stored.createdAt());
		transactions.update(userId, changed, changes, now);
		return detail(userId, changed, today);
	}

	private Detail detail(UUID userId, Stored stored, LocalDate today) {
		return new Detail(stored, rules.periodOf(userId, stored.movement(), today),
				transactions.changesOf(userId, stored.id()));
	}

	/** For good, with its history. */
	@Transactional
	public void delete(Target target) {
		transactions.delete(target.userId(), lock(target).id());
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
