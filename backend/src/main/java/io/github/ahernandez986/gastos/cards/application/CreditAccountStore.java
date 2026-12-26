package io.github.ahernandez986.gastos.cards.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.cards.domain.CreditAccount;

public interface CreditAccountStore {

	/** The accounts of the user, the oldest first. */
	List<CreditAccount> findAll(UUID userId);

	Optional<CreditAccount> find(UUID userId, UUID accountId);

	/** The account that this request of the user created. */
	Optional<CreditAccount> findByRequest(UUID userId, UUID requestId);

	int count(UUID userId);

	void add(UUID userId, UUID requestId, CreditAccount account, Instant now);

	/** Leaves the account, its confirmed cutoffs and its cards as they are here. */
	void update(UUID userId, CreditAccount account, Instant now);

	/** With its rules, its cutoffs and its cards. */
	void delete(UUID userId, UUID accountId);

	/** Everything that this module keeps about the user. Without anything it does nothing. */
	void deleteAll(UUID userId);

}
