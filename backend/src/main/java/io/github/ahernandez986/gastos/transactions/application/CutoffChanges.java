package io.github.ahernandez986.gastos.transactions.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.CurrentSessions;
import io.github.ahernandez986.gastos.cards.AccountCutoffs;
import io.github.ahernandez986.gastos.cards.AccountCutoffs.CutoffChange;
import io.github.ahernandez986.gastos.cards.AccountDays.AccountPeriod;
import io.github.ahernandez986.gastos.transactions.application.TransactionConflictException.Reason;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Relocations;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Confirms the cutoffs of the authenticated user, and says which transactions changed period. None of them
 * is written: their period comes from their date, unless the person moved them.
 */
@Service
public class CutoffChanges {

	private static final int MAX_LISTED = 100;

	private final CurrentSessions sessions;

	private final AccountCutoffs cutoffs;

	private final TransactionStore transactions;

	private final Clock clock;

	CutoffChanges(CurrentSessions sessions, AccountCutoffs cutoffs, TransactionStore transactions, Clock clock) {
		this.sessions = sessions;
		this.cutoffs = cutoffs;
		this.transactions = transactions;
		this.clock = clock;
	}

	/** Who asks for a change, of which period, and the version of the account that they saw. */
	public record Target(UUID userId, UUID sessionId, UUID accountId, int period, int version) {
	}

	/** @param movedByHand into that period or out of it, or whose date is now in another one */
	public record Result(AccountPeriod period, Relocations relocated, List<Stored> movedByHand) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Result";
		}

	}

	/**
	 * @param cutoff null to go back to the estimated one
	 * @throws AccountNotFoundException if the account or the period is not of the user
	 * @throws io.github.ahernandez986.gastos.cards.CutoffRejectedException if it cannot end on that day
	 * @throws TransactionConflictException if a transaction moved by hand would be in a period to come
	 */
	@Transactional
	public Result change(Target target, LocalDate cutoff) {
		UUID userId = target.userId();
		UUID accountId = target.accountId();
		sessions.requireOpenAndLockUser(userId, target.sessionId());
		LocalDate today = LocalDate.ofInstant(clock.instant(), MovementRules.ZONE);
		CutoffChange change = cutoffs.change(userId, accountId, target.version(), target.period(), cutoff, today)
			.orElseThrow(AccountNotFoundException::new);
		if (transactions.lastPeriodMovedTo(userId, accountId) > change.openPeriod()) {
			throw new TransactionConflictException(Reason.MOVED_TO_FUTURE_PERIOD);
		}
		return new Result(change.period(),
				transactions.relocated(userId, accountId, change.moved(), MAX_LISTED),
				transactions.movedByHand(userId, accountId, List.of(target.period(), target.period() + 1), change.moved(),
						MAX_LISTED));
	}

}
