package io.github.ahernandez986.gastos.transactions.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.ahernandez986.gastos.auth.CurrentSessions;
import io.github.ahernandez986.gastos.cards.AccountOutlook;
import io.github.ahernandez986.gastos.cards.AccountOutlook.Outlook;
import io.github.ahernandez986.gastos.cards.AccountOutlook.Period;
import io.github.ahernandez986.gastos.installments.PurchaseCharges;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Days;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Filter;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Listing;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.PeriodPart;
import io.github.ahernandez986.gastos.transactions.application.TransactionStore.Stored;
import io.github.ahernandez986.gastos.transactions.domain.LimitUse;
import io.github.ahernandez986.gastos.transactions.domain.PeriodSpending;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** What the authenticated user sees at a glance of one account. */
@Service
public class AccountSummaries {

	private static final int LATEST = 3;

	private static final int NEAR_CUTOFF = 10;

	private static final Filter EVERYTHING = new Filter(null, null);

	private final CurrentSessions sessions;

	private final AccountOutlook accounts;

	private final TransactionStore transactions;

	private final Clock clock;

	AccountSummaries(CurrentSessions sessions, AccountOutlook accounts, TransactionStore transactions, Clock clock) {
		this.sessions = sessions;
		this.accounts = accounts;
		this.transactions = transactions;
		this.clock = clock;
	}

	/**
	 * @param period the open one
	 * @param limit null if the account has none
	 * @param latest the newest first
	 * @param nearCutoff the ones that the bank may charge in the next period
	 * @param pending the first one to pay first
	 * @param counted what each purchase in installments and its refunds add to their period, by identifier
	 */
	public record Summary(LocalDate today, Period period, PeriodSpending spending, LimitUse limit,
			List<Stored> latest, Listing nearCutoff, List<Pending> pending, Installments installments,
			Map<UUID, BigDecimal> counted) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Summary";
		}

	}

	/** A closed period whose payment date has not passed. */
	public record Pending(Period period, BigDecimal spent) {

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Pending";
		}

	}

	/**
	 * Of the whole account.
	 * @param spent in the open period, without the refunds
	 * @param pending after the open period
	 * @param active how many purchases have an installment in the open period or later
	 */
	public record Installments(BigDecimal spent, BigDecimal pending, int active) {

		static Installments of(List<PlannedPurchase> purchases, int open) {
			List<PurchaseCharges> active = purchases.stream()
				.map(PlannedPurchase::charges)
				.filter(charges -> charges.numberIn(open) > 0 || charges.pendingAfter(open).signum() > 0)
				.toList();
			return new Installments(sum(active, charges -> charges.chargedIn(open)),
					sum(active, charges -> charges.pendingAfter(open)), active.size());
		}

		private static BigDecimal sum(List<PurchaseCharges> all, Function<PurchaseCharges, BigDecimal> amount) {
			return all.stream().map(amount).reduce(new BigDecimal("0.00"), BigDecimal::add);
		}

		/** Records print their fields, and these are personal data. */
		@Override
		public String toString() {
			return "Installments";
		}

	}

	/**
	 * Its several queries see the same data.
	 * @throws AccountNotFoundException if the account is not of the user
	 */
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public Summary of(UUID userId, UUID sessionId, UUID accountId) {
		sessions.requireOpen(userId, sessionId);
		LocalDate today = LocalDate.ofInstant(clock.instant(), MovementRules.ZONE);
		Outlook account = accounts.find(userId, accountId, today).orElseThrow(AccountNotFoundException::new);
		Days open = days(userId, accountId, account.open());
		List<Days> periods = new ArrayList<>(List.of(open));
		account.unpaid().forEach(period -> periods.add(days(userId, accountId, period)));
		Map<Integer, List<PeriodSpending.Part>> parts = transactions.parts(userId, accountId, periods)
			.stream()
			.collect(Collectors.groupingBy(PeriodPart::period,
					Collectors.mapping(PeriodPart::part, Collectors.toList())));
		List<PlannedPurchase> planned = PlannedPurchase.allOf(transactions.planned(userId, List.of(accountId)),
				id -> account.calendar());
		PeriodSpending spending = spendingOf(parts, planned, account.open());
		// Nothing is recorded in the future, so before that day there is nothing to look for.
		Listing nearCutoff = today.isBefore(account.nearCutoffFrom()) ? new Listing(0, List.of())
				: transactions.datedFrom(open, account.nearCutoffFrom(), NEAR_CUTOFF);
		return new Summary(today, account.open(), spending,
				account.spendingLimit() == null ? null : LimitUse.of(spending.total(), account.spendingLimit()),
				transactions.list(open, EVERYTHING, null, LATEST), nearCutoff,
				account.unpaid()
					.stream()
					.map(period -> new Pending(period, spendingOf(parts, planned, period).total()))
					.toList(),
				Installments.of(planned, account.open().number()), PlannedPurchase.countedOf(planned));
	}

	private static PeriodSpending spendingOf(Map<Integer, List<PeriodSpending.Part>> parts,
			List<PlannedPurchase> planned, Period period) {
		return new PeriodSpending(Stream
			.concat(parts.getOrDefault(period.number(), List.of()).stream(),
					planned.stream().flatMap(purchase -> purchase.partsIn(period.number()).stream()))
			.toList());
	}

	private static Days days(UUID userId, UUID accountId, Period period) {
		return new Days(userId, accountId, period.number(), period.start(), period.cutoff());
	}

}
