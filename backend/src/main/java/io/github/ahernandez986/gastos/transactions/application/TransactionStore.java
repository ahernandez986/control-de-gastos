package io.github.ahernandez986.gastos.transactions.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.ahernandez986.gastos.transactions.domain.Category;
import io.github.ahernandez986.gastos.transactions.domain.FieldChange;
import io.github.ahernandez986.gastos.transactions.domain.Kind;
import io.github.ahernandez986.gastos.transactions.domain.Movement;

public interface TransactionStore {

	/**
	 * @param id of the transaction
	 * @param version grows with every edit
	 * @param category the one that it counts in: a refund with a purchase uses the one of that purchase
	 */
	record Stored(UUID id, int version, Kind kind, Movement movement, Category category, Instant createdAt) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Stored";
		}

	}

	/** The transactions of an account between two days, both included. */
	record Days(UUID userId, UUID accountId, LocalDate first, LocalDate last) {
	}

	/**
	 * @param cardId null for every card
	 * @param category null for every category
	 */
	record Filter(UUID cardId, CategoryFilter category) {
	}

	/** @param category null for the transactions without one */
	record CategoryFilter(Category category) {
	}

	/** The last transaction of a page. */
	record Cursor(LocalDate date, Instant createdAt, UUID id) {
	}

	/**
	 * @param spent in those days, whatever the filter. Negative if the refunds exceed the purchases
	 * @param count of the ones that match it
	 * @param matching what those add up to
	 */
	record Totals(BigDecimal spent, int count, BigDecimal matching) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Totals";
		}

	}

	record PastChange(FieldChange change, Instant changedAt) {
	}

	/** The transaction that this request of the user recorded. */
	Optional<Stored> findByRequest(UUID userId, UUID requestId);

	Optional<Stored> find(UUID userId, UUID id);

	/** The refunds of a purchase, the newest first. */
	List<Stored> refundsOf(UUID userId, UUID purchaseId);

	/** The newest first. */
	List<PastChange> changesOf(UUID userId, UUID id);

	Totals totals(Days days, Filter filter);

	/**
	 * The newest first.
	 * @param after null for the first page
	 */
	List<Stored> list(Days days, Filter filter, Cursor after, int limit);

	/** How many the user has recorded from that moment on. */
	int countSince(UUID userId, Instant from);

	/** How many times the user has edited, from that moment on, the transactions that they still have. */
	int countEditsSince(UUID userId, Instant from);

	void add(UUID userId, UUID requestId, Stored transaction);

	/** Stores its new values and version, and adds the changes to its history. */
	void update(UUID userId, Stored transaction, List<FieldChange> changes, Instant now);

	/** Its history goes with it. */
	void delete(UUID userId, UUID id);

	/** Everything that this module keeps about the user. Without anything it does nothing. */
	void deleteAll(UUID userId);

}
