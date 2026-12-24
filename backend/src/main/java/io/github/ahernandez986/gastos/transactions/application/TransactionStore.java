package io.github.ahernandez986.gastos.transactions.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.transactions.domain.Purchase;

public interface TransactionStore {

	/** @param id of the transaction */
	record Stored(UUID id, Purchase purchase) {
	}

	/** The purchase that this request of the user recorded. */
	Optional<Stored> findByRequest(UUID userId, UUID requestId);

	/** How many the user has recorded from that moment on. */
	int countSince(UUID userId, Instant from);

	void add(UUID userId, UUID requestId, Stored transaction, Instant now);

	/** Everything that this module keeps about the user. Without anything it does nothing. */
	void deleteAll(UUID userId);

}
