package io.github.ahernandez986.gastos.transactions.application;

import java.util.UUID;

import io.github.ahernandez986.gastos.transactions.CapturedPurchases;
import io.github.ahernandez986.gastos.transactions.domain.InvalidMovementException;
import io.github.ahernandez986.gastos.transactions.domain.Kind;
import io.github.ahernandez986.gastos.transactions.domain.Merchant;
import io.github.ahernandez986.gastos.transactions.domain.Movement;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
class PurchasesWithoutThePerson implements CapturedPurchases {

	private final RecordTransaction recording;

	PurchasesWithoutThePerson(RecordTransaction recording) {
		this.recording = recording;
	}

	/** An exception that left this method would undo the transaction of the caller, so the expected ones do not. */
	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public Outcome record(UUID userId, UUID requestId, CapturedPurchase purchase) {
		try {
			Movement movement = new Movement(purchase.accountId(), purchase.cardId(), purchase.amount(),
					new Merchant(purchase.merchant()), purchase.date(), null);
			return new Outcome(recording
				.addWithLockedUser(userId, requestId, new Kind(Kind.Type.PURCHASE, null), movement)
				.transaction()
				.id(), null);
		}
		catch (InvalidMovementException ex) {
			return new Outcome(null, Rejection.INVALID_DATA);
		}
		catch (TransactionConflictException ex) {
			return new Outcome(null, switch (ex.reason()) {
				case DATE_OUT_OF_RANGE -> Rejection.DATE_OUT_OF_RANGE;
				case ACCOUNT_ARCHIVED -> Rejection.ACCOUNT_ARCHIVED;
				case DAILY_LIMIT_REACHED -> Rejection.DAILY_LIMIT_REACHED;
				default -> throw ex;
			});
		}
	}

	@Override
	public boolean accepts(String merchant) {
		try {
			new Merchant(merchant);
			return true;
		}
		catch (InvalidMovementException ex) {
			return false;
		}
	}

}
