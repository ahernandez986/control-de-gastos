package io.github.ahernandez986.gastos.transactions.application;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import io.github.ahernandez986.gastos.transactions.application.TransactionConflictException.Reason;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import io.github.ahernandez986.gastos.transactions.domain.InvalidMovementException;
import io.github.ahernandez986.gastos.transactions.domain.Kind;
import io.github.ahernandez986.gastos.transactions.domain.Movement;
import io.github.ahernandez986.gastos.transactions.domain.PurchaseRefunds;
import org.springframework.stereotype.Component;

/**
 * Keeps each purchase and its refunds together. Whoever writes has already locked the user, so nobody adds
 * a refund between the check and the change.
 */
@Component
class RefundRules {

	private final TransactionStore transactions;

	RefundRules(TransactionStore transactions) {
		this.transactions = transactions;
	}

	/**
	 * @return its purchase, or null if it has none
	 * @throws TransactionNotFoundException if the user has no such purchase
	 */
	Stored purchaseOf(UUID userId, Kind kind) {
		return kind.linked() ? findPurchase(userId, kind.purchaseId()) : null;
	}

	private Stored findPurchase(UUID userId, UUID id) {
		return transactions.find(userId, id)
			.filter(found -> found.kind().type() == Kind.Type.PURCHASE)
			.orElseThrow(TransactionNotFoundException::new);
	}

	/** @param purchase the one of the refund, or null if it has none */
	void checkNew(UUID userId, Stored purchase, Movement refund) {
		if (purchase != null) {
			if (purchase.cancelled()) {
				throw new TransactionConflictException(Reason.PURCHASE_CANCELLED);
			}
			check(purchase.movement(), Stream.concat(refundsOf(userId, purchase), Stream.of(refund)).toList());
		}
	}

	/** On either side: a purchase with refunds, or a refund with its purchase. */
	void checkEdit(UUID userId, Stored stored, Movement edited) {
		if (stored.kind().type() == Kind.Type.PURCHASE) {
			List<Movement> refunds = refundsOf(userId, stored).toList();
			if (!refunds.isEmpty() && !edited.accountId().equals(stored.movement().accountId())) {
				throw new TransactionConflictException(Reason.PURCHASE_HAS_REFUNDS);
			}
			check(edited, refunds);
		}
		else if (stored.kind().linked()) {
			Stored purchase = findPurchase(userId, stored.kind().purchaseId());
			Stream<Movement> others = transactions.refundsOf(userId, purchase.id())
				.stream()
				.filter(refund -> !refund.id().equals(stored.id()))
				.map(Stored::movement);
			check(purchase.movement(), Stream.concat(others, Stream.of(edited)).toList());
		}
	}

	void checkDeletion(UUID userId, Stored stored) {
		if (refundsOf(userId, stored).findAny().isPresent()) {
			throw new TransactionConflictException(Reason.PURCHASE_HAS_REFUNDS);
		}
	}

	private Stream<Movement> refundsOf(UUID userId, Stored purchase) {
		return transactions.refundsOf(userId, purchase.id()).stream().map(Stored::movement);
	}

	static void check(Movement purchase, List<Movement> refunds) {
		new PurchaseRefunds(purchase, refunds).mismatch().ifPresent(mismatch -> {
			throw switch (mismatch) {
				// The app offers no other account, unless the purchase has just moved.
				case OTHER_ACCOUNT -> new InvalidMovementException(InvalidMovementException.Reason.INVALID_DATA);
				case BEFORE_PURCHASE -> new TransactionConflictException(Reason.REFUND_BEFORE_PURCHASE);
				case EXCEEDS_PURCHASE -> new TransactionConflictException(Reason.REFUND_EXCEEDS_PURCHASE);
			};
		});
	}

}
