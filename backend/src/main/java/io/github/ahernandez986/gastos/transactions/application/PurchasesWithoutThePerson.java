package io.github.ahernandez986.gastos.transactions.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import io.github.ahernandez986.gastos.transactions.CapturedPurchases;
import io.github.ahernandez986.gastos.transactions.application.RecordTransaction.Origin;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import io.github.ahernandez986.gastos.transactions.domain.InvalidMovementException;
import io.github.ahernandez986.gastos.transactions.domain.Kind;
import io.github.ahernandez986.gastos.transactions.domain.Merchant;
import io.github.ahernandez986.gastos.transactions.domain.Movement;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
class PurchasesWithoutThePerson implements CapturedPurchases {

	private static final int DAYS_TO_CANCEL = 30;

	private final RecordTransaction recording;

	private final TransactionStore transactions;

	private final Clock clock;

	PurchasesWithoutThePerson(RecordTransaction recording, TransactionStore transactions, Clock clock) {
		this.recording = recording;
		this.transactions = transactions;
		this.clock = clock;
	}

	/** An exception that left this method would undo the transaction of the caller, so the expected ones do not. */
	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public Outcome record(UUID userId, UUID requestId, CapturedPurchase purchase) {
		try {
			Merchant merchant = new Merchant(purchase.merchant());
			Movement movement = new Movement(purchase.accountId(), purchase.cardId(), purchase.amount(), merchant,
					purchase.date(),
					transactions.lastChosenCategory(userId, Merchant.normalized(merchant.value())).orElse(null));
			return new Outcome(recording
				.addWithLockedUser(userId, requestId, new Kind(Kind.Type.PURCHASE, null), movement,
						new Origin(merchant.value(), false))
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

	/** Another version, so that whoever had it open does not change it without seeing this. */
	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public Cancellation cancel(UUID userId, CancelledPurchase cancelled) {
		String merchant = Merchant.normalized(cancelled.merchant());
		List<Stored> found = transactions
			.purchasesOf(userId, cancelled.cardIds(), cancelled.amount(), cancelled.date().minusDays(DAYS_TO_CANCEL),
					cancelled.date())
			.stream()
			.filter(purchase -> Stream
				.of(purchase.movement().merchant().value(), cancelled.originalMerchants().get(purchase.id()))
				.anyMatch(name -> name != null && Merchant.normalized(name).equals(merchant)))
			.toList();
		if (found.size() != 1) {
			return new Cancellation(null, found.isEmpty() ? Obstacle.NOT_FOUND : Obstacle.SEVERAL);
		}
		Stored purchase = found.getFirst();
		if (!transactions.refundsOf(userId, purchase.id()).isEmpty()) {
			return new Cancellation(null, Obstacle.WITH_REFUNDS);
		}
		// In the period of its date: one that the person can no longer move must not block a cutoff.
		transactions.update(userId,
				new Stored(purchase.id(), purchase.version() + 1, purchase.kind(), purchase.movement(),
						purchase.category(), null, purchase.installments(), purchase.createdAt(), true,
						purchase.choice()),
				List.of(), clock.instant());
		return new Cancellation(purchase.id(), null);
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
