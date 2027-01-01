package io.github.ahernandez986.gastos.transactions.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.ahernandez986.gastos.transactions.SampleTransactions;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import io.github.ahernandez986.gastos.transactions.domain.Category;
import io.github.ahernandez986.gastos.transactions.domain.CategoryChoice;
import io.github.ahernandez986.gastos.transactions.domain.Kind;
import io.github.ahernandez986.gastos.transactions.domain.Merchant;
import io.github.ahernandez986.gastos.transactions.domain.Movement;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
class TransactionsOfTheDemo implements SampleTransactions {

	private final TransactionStore transactions;

	TransactionsOfTheDemo(TransactionStore transactions) {
		this.transactions = transactions;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void record(UUID userId, List<SamplePurchase> purchases, Instant now) {
		List<Stored> stored = new ArrayList<>();
		for (int i = 0; i < purchases.size(); i++) {
			SamplePurchase sample = purchases.get(i);
			// Each one a moment after the one before, because the lists and the last used card go by it.
			Instant recordedAt = now.minusMillis(purchases.size() - 1L - i);
			Category category = sample.category() == null ? null : Category.valueOf(sample.category());
			Movement bought = new Movement(sample.accountId(), sample.cardId(), sample.amount(),
					new Merchant(sample.merchant()), sample.date(), category);
			Stored purchase = new Stored(UUID.randomUUID(), 1, new Kind(Kind.Type.PURCHASE, null), bought, category, null,
					sample.installments(), recordedAt, false, CategoryChoice.ofNew(bought, null, true, recordedAt));
			stored.add(purchase);
			if (sample.refund() != null) {
				Movement refund = new Movement(sample.accountId(), sample.cardId(), sample.refund().amount(),
						bought.merchant(), sample.refund().date(), null);
				RefundRules.check(bought, List.of(refund));
				stored.add(new Stored(UUID.randomUUID(), 1, new Kind(Kind.Type.REFUND, purchase.id()), refund, category,
						null, null, recordedAt, false, CategoryChoice.ofNew(refund, null, true, recordedAt)));
			}
		}
		transactions.addAll(userId, stored);
	}

}
