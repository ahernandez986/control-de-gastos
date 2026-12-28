package io.github.ahernandez986.gastos.demo.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import io.github.ahernandez986.gastos.auth.DemoData;
import io.github.ahernandez986.gastos.cards.SampleAccounts;
import io.github.ahernandez986.gastos.cards.SampleAccounts.Opened;
import io.github.ahernandez986.gastos.cards.SampleAccounts.SampleAccount;
import io.github.ahernandez986.gastos.cards.SampleAccounts.SampleCard;
import io.github.ahernandez986.gastos.transactions.SampleTransactions;
import io.github.ahernandez986.gastos.transactions.SampleTransactions.SamplePurchase;
import io.github.ahernandez986.gastos.transactions.SampleTransactions.SampleRefund;
import org.springframework.stereotype.Component;

/**
 * Two accounts and their purchases, all invented, with dates that depend on the day the demo starts.
 * InventedDataTests checks them on every day of two years.
 */
@Component
class InventedData implements DemoData {

	private static final ZoneId ZONE = ZoneId.of("America/Mexico_City");

	/** What was bought in the open period is newer than this, whatever day banks close. */
	private static final int DAYS_SINCE_CUTOFF = 10;

	private static final int DAYS_SINCE_CUTOFF_TO_PAY = 18;

	private final SampleAccounts accounts;

	private final SampleTransactions transactions;

	InventedData(SampleAccounts accounts, SampleTransactions transactions) {
		this.accounts = accounts;
		this.transactions = transactions;
	}

	@Override
	public void fill(UUID userId, Instant now) {
		LocalDate today = LocalDate.ofInstant(now, ZONE);
		// The accounts are listed by when they were created.
		Opened nearLimit = accounts.open(userId,
				new SampleAccount("BANAMEX", "Diario", null, today.minusDays(DAYS_SINCE_CUTOFF), 20,
						new BigDecimal("8000.00"),
						List.of(new SampleCard("123", "PHYSICAL"), new SampleCard("456", "VIRTUAL"))),
				today, now.minusMillis(1));
		Opened toPay = accounts.open(userId,
				new SampleAccount("BANORTE", "Viajes", "4321", today.minusDays(DAYS_SINCE_CUTOFF_TO_PAY), null, null,
						List.of(new SampleCard("8765", "PHYSICAL"))),
				today, now);
		// The app opens the account of the last purchase.
		transactions.record(userId,
				Stream.of(closed(toPay), openToPay(toPay, today), closedNearLimit(nearLimit), openNearLimit(nearLimit, today))
					.flatMap(List::stream)
					.toList(),
				now);
	}

	private static List<SamplePurchase> closed(Opened account) {
		LocalDate cutoff = account.lastCutoff();
		return List.of(bought(account, 0, cutoff.minusDays(19), "2150.00", "Vuelos Ejemplo", "TRAVEL"),
				bought(account, 0, cutoff.minusDays(15), "980.00", "Hotel Mirador", "TRAVEL"),
				bought(account, 0, cutoff.minusDays(11), "365.50", "Restaurante La Palma", "RESTAURANTS"),
				bought(account, 0, cutoff.minusDays(7), "240.00", "Taxi Rápido", "TRANSPORT"),
				bought(account, 0, cutoff.minusDays(4), "415.00", "Museo Central", "ENTERTAINMENT"));
	}

	private static List<SamplePurchase> openToPay(Opened account, LocalDate today) {
		return List.of(bought(account, 0, today.minusDays(12), "560.00", "Gasolinera Norte", "TRANSPORT"),
				bought(account, 0, today.minusDays(8), "1320.00", "Muebles Roble", "HOME"),
				bought(account, 0, today.minusDays(5), "275.00", "Cine Estrella", "ENTERTAINMENT"),
				bought(account, 0, today.minusDays(2), "189.00", "Restaurante La Palma", "RESTAURANTS"));
	}

	private static List<SamplePurchase> closedNearLimit(Opened account) {
		LocalDate cutoff = account.lastCutoff();
		// The subscription comes back about a month later.
		return List.of(bought(account, 1, cutoff.minusDays(20), "199.00", "Series en Casa", "SUBSCRIPTIONS"),
				bought(account, 0, cutoff.minusDays(17), "1180.00", "Supermercado Luna", "GROCERIES"),
				bought(account, 0, cutoff.minusDays(14), "620.00", "Gasolinera Norte", "TRANSPORT"),
				bought(account, 1, cutoff.minusDays(10), "845.00", "Tienda Azul", "ONLINE_SHOPPING"),
				// 749 pesos in each period, also in the open one.
				new SamplePurchase(account.id(), account.cards().get(1), cutoff.minusDays(8), new BigDecimal("4494.00"),
						"Electrónica Ejemplo", "ONLINE_SHOPPING", 6, null),
				bought(account, 0, cutoff.minusDays(6), "1045.50", "Supermercado Luna", "GROCERIES"),
				bought(account, 0, cutoff.minusDays(3), "150.00", "Farmacia Sol", "HEALTH"));
	}

	/** With the installment of 749 pesos they add up to 6,240, 78 percent of the limit. The app warns from 80. */
	private static List<SamplePurchase> openNearLimit(Opened account, LocalDate today) {
		SamplePurchase clothes = bought(account, 1, today.minusDays(8), "1899.00", "Tienda Azul", "CLOTHING");
		return List.of(bought(account, 0, today.minusDays(9), "1250.00", "Supermercado Luna", "GROCERIES"),
				new SamplePurchase(clothes.accountId(), clothes.cardId(), clothes.date(), clothes.amount(),
						clothes.merchant(), clothes.category(), null,
						new SampleRefund(today.minusDays(3), new BigDecimal("600.00"))),
				bought(account, 0, today.minusDays(7), "640.00", "Gasolinera Norte", "TRANSPORT"),
				bought(account, 0, today.minusDays(5), "485.50", "Restaurante La Palma", "RESTAURANTS"),
				bought(account, 0, today.minusDays(4), "312.50", "Farmacia Sol", "HEALTH"),
				bought(account, 0, today.minusDays(2), "1118.00", "Supermercado Luna", "GROCERIES"),
				bought(account, 1, today.minusDays(1), "199.00", "Series en Casa", "SUBSCRIPTIONS"),
				bought(account, 0, today.minusDays(1), "102.00", "Café Ejemplo", "RESTAURANTS"),
				bought(account, 0, today, "85.00", "Café Ejemplo", null));
	}

	private static SamplePurchase bought(Opened account, int card, LocalDate date, String amount, String merchant,
			String category) {
		return new SamplePurchase(account.id(), account.cards().get(card), date, new BigDecimal(amount), merchant,
				category, null, null);
	}

}
