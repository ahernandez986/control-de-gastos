package io.github.ahernandez986.gastos.transactions.application;

import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.transactions.CompletedMovements;
import io.github.ahernandez986.gastos.transactions.domain.Category;
import io.github.ahernandez986.gastos.transactions.domain.InvalidMovementException;
import io.github.ahernandez986.gastos.transactions.domain.Kind;
import io.github.ahernandez986.gastos.transactions.domain.Merchant;
import io.github.ahernandez986.gastos.transactions.domain.Movement;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
class MovementsFromNotifications implements CompletedMovements {

	private final RecordTransaction recording;

	private final TransactionStore transactions;

	MovementsFromNotifications(RecordTransaction recording, TransactionStore transactions) {
		this.recording = recording;
		this.transactions = transactions;
	}

	/** An exception that left this method would undo the transaction of the caller, so the expected ones do not. */
	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public Outcome record(UUID userId, UUID requestId, CompletedMovement completed, String bankMerchant) {
		try {
			return new Outcome(recording.addWithLockedUser(userId, requestId, kind(completed), movement(completed),
						new RecordTransaction.Origin(bankMerchant, true))
				.transaction()
				.id(), null);
		}
		catch (InvalidMovementException ex) {
			return new Outcome(null, switch (ex.reason()) {
				case INVALID_DATA -> Rejection.INVALID_DATA;
				case MERCHANT_NOT_ALLOWED -> Rejection.MERCHANT_NOT_ALLOWED;
			});
		}
		catch (AccountNotFoundException ex) {
			return new Outcome(null, Rejection.UNKNOWN_ACCOUNT);
		}
		catch (TransactionConflictException ex) {
			return new Outcome(null, switch (ex.reason()) {
				case DATE_OUT_OF_RANGE -> Rejection.DATE_OUT_OF_RANGE;
				case ACCOUNT_ARCHIVED -> Rejection.ACCOUNT_ARCHIVED;
				case DAILY_LIMIT_REACHED -> Rejection.DAILY_LIMIT_REACHED;
				case DEMO_LIMIT_REACHED -> Rejection.DEMO_LIMIT_REACHED;
				case ALREADY_CREATED -> Rejection.ALREADY_RECORDED;
				default -> throw ex;
			});
		}
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public boolean isRecorded(UUID userId, UUID requestId, CompletedMovement completed) {
		try {
			Kind kind = kind(completed);
			Movement movement = movement(completed);
			return transactions.findByRequest(userId, requestId)
				.filter(stored -> stored.kind().equals(kind) && stored.movement().equals(movement))
				.isPresent();
		}
		catch (InvalidMovementException ex) {
			return false;
		}
	}

	private static Kind kind(CompletedMovement completed) {
		return new Kind(
				Optional.ofNullable(completed.type()).map(type -> named(Kind.Type.class, type)).orElse(Kind.Type.PURCHASE),
				null);
	}

	private static Movement movement(CompletedMovement completed) {
		return new Movement(completed.accountId(), completed.cardId(), completed.amount(),
				new Merchant(completed.merchant()), completed.date(),
				completed.category() == null ? null : named(Category.class, completed.category()));
	}

	private static <T extends Enum<T>> T named(Class<T> type, String name) {
		try {
			return Enum.valueOf(type, name);
		}
		catch (IllegalArgumentException ex) {
			throw new InvalidMovementException(InvalidMovementException.Reason.INVALID_DATA);
		}
	}

}
