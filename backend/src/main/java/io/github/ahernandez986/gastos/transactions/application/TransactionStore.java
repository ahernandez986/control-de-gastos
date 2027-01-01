package io.github.ahernandez986.gastos.transactions.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import io.github.ahernandez986.gastos.cards.AccountCutoffs.MovedDays;
import io.github.ahernandez986.gastos.transactions.domain.Category;
import io.github.ahernandez986.gastos.transactions.domain.CategoryChoice;
import io.github.ahernandez986.gastos.transactions.domain.FieldChange;
import io.github.ahernandez986.gastos.transactions.domain.Kind;
import io.github.ahernandez986.gastos.transactions.domain.Movement;
import io.github.ahernandez986.gastos.transactions.domain.PeriodSpending;

public interface TransactionStore {

	/**
	 * @param id of the transaction
	 * @param version grows with every edit
	 * @param category the one that it counts in: a refund with a purchase uses the one of that purchase
	 * @param movedToPeriod where the person put it, or null if it counts in the period of its date
	 * @param installments the months of a purchase, or null if it is a single payment
	 * @param cancelled whether the bank cancelled it, so it is in no total
	 * @param choice what it teaches about the category of its merchant
	 */
	record Stored(UUID id, int version, Kind kind, Movement movement, Category category, Integer movedToPeriod,
			Integer installments, Instant createdAt, boolean cancelled, CategoryChoice choice) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Stored";
		}

	}

	/** The transactions of an account in one period. Both days are included. */
	record Days(UUID userId, UUID accountId, int period, LocalDate first, LocalDate last) {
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
	 * Without the amounts of the purchases in installments and their refunds, which {@link PlannedPurchase} adds.
	 * A cancelled one counts, because it is in the list, but it adds nothing.
	 * @param spent in that period, whatever the filter. Negative if the refunds exceed the purchases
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

	/** One that counts in another period because the dates of the periods changed. */
	record Relocated(Stored transaction, int fromPeriod, int toPeriod) {
	}

	/**
	 * @param count of all of them
	 * @param newest the first ones, the newest first
	 */
	record Relocations(int count, List<Relocated> newest) {
	}

	/** What a card and a category add up to in one of the periods. */
	record PeriodPart(int period, PeriodSpending.Part part) {
	}

	/**
	 * @param count of all of them
	 * @param newest the first ones, the newest first
	 */
	record Listing(int count, List<Stored> newest) {
	}

	record PastChange(FieldChange change, Instant changedAt) {
	}

	/** The transaction that this request of the user recorded. */
	Optional<Stored> findByRequest(UUID userId, UUID requestId);

	Optional<Stored> find(UUID userId, UUID id);

	/**
	 * The last category that the user chose for that merchant in any of their purchases. Empty if they never
	 * did, or if the last time they chose to have none.
	 */
	Optional<Category> lastChosenCategory(UUID userId, String merchantKey);

	/** The refunds of a purchase, the newest first. */
	List<Stored> refundsOf(UUID userId, UUID purchaseId);

	/** The ones that are not cancelled, with any of those cards and exactly that amount. Both days are included. */
	List<Stored> purchasesOf(UUID userId, Set<UUID> cardIds, BigDecimal amount, LocalDate first, LocalDate last);

	/** The newest first. */
	List<PastChange> changesOf(UUID userId, UUID id);

	Totals totals(Days days, Filter filter);

	/**
	 * The newest first.
	 * @param after null for the first page
	 */
	List<Stored> list(Days days, Filter filter, Cursor after, int limit);

	/** The sums of each card and category in several periods of an account, with the same rule as {@link #totals}. */
	List<PeriodPart> parts(UUID userId, UUID accountId, List<Days> periods);

	/** The purchases in installments of those accounts and their refunds, without the cancelled ones, of any period and in any order. */
	List<Stored> planned(UUID userId, List<UUID> accountIds);

	/** The ones dated in the period from that day on, without the cancelled ones and the ones moved by hand. */
	Listing datedFrom(Days days, LocalDate from, int limit);

	/** The ones of an account in those days, without the ones moved by hand, which stay where they are, and the cancelled ones. */
	Relocations relocated(UUID userId, UUID accountId, List<MovedDays> days, int limit);

	/** The ones of an account that the person moved to any of those periods, or from any of those days, the newest first. */
	List<Stored> movedByHand(UUID userId, UUID accountId, List<Integer> periods, List<MovedDays> days, int limit);

	/** The last period of an account with something moved by hand, or 0. */
	int lastPeriodMovedTo(UUID userId, UUID accountId);

	/** How many the user has. */
	int count(UUID userId);

	/** How many the user has recorded from that moment on. */
	int countSince(UUID userId, Instant from);

	/** How many times the user has edited, from that moment on, the transactions that they still have. */
	int countEditsSince(UUID userId, Instant from);

	void add(UUID userId, UUID requestId, Stored transaction);

	/** Many at once, which no form of the app sent. Each refund goes after its purchase. */
	void addAll(UUID userId, List<Stored> transactions);

	/** Stores its new values and version, and adds the changes to its history. */
	void update(UUID userId, Stored transaction, List<FieldChange> changes, Instant now);

	/** Its history goes with it. */
	void delete(UUID userId, UUID id);

	/** Everything that this module keeps about the user. Without anything it does nothing. */
	void deleteAll(UUID userId);

}
