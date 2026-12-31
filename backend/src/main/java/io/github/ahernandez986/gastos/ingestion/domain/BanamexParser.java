package io.github.ahernandez986.gastos.ingestion.domain;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the notifications of Banamex, whose format is in docs/PROYECTO.md, section 5. */
public final class BanamexParser {

	private static final String AMOUNT = "\\$ ?(?<amount>\\d{1,3}(?:,\\d{3}){0,3}\\.\\d{2}|\\d{1,10}\\.\\d{2})";

	private static final String MOMENT = " +el +(?<date>\\d{2}/\\d{2}/)(?<year>\\d{4}|\\d{2}) +(?<time>\\d{2}:\\d{2}:\\d{2} +[AP]M)";

	private static final String AUTHORIZATION = "\\. +Auto\\. +(?<auth>\\d{1,20})\\.?";

	/** The only product seen so far. A text with another one stays unknown. */
	private static final Pattern PURCHASE = Pattern
		.compile("Retiro/Compra +(?<merchant>\\S.*?)(?: +-)? +CLASICA BANAMEX(?: +ADICIONAL)? *(?<ending>\\d{3}) +monto +"
				+ AMOUNT + MOMENT + AUTHORIZATION);

	private static final Pattern CHECKING_ACCOUNT = Pattern
		.compile("Retiro/Compra +Cheques +M\\.N\\. *\\d{3,4} +monto +" + AMOUNT + MOMENT + AUTHORIZATION);

	private static final Pattern DEPOSIT = Pattern.compile("Dep[oó]sito +\\S.*? +monto +" + AMOUNT + MOMENT + ".*");

	private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}]");

	private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd/MM/uuuu hh:mm:ss a", Locale.ENGLISH)
		.withResolverStyle(ResolverStyle.STRICT);

	private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999.99");

	public Reading read(NotificationText text) {
		String line = text.value().replaceAll("[\\h\\v]", " ");
		if (CHECKING_ACCOUNT.matcher(line).matches() || DEPOSIT.matcher(line).matches()) {
			return new Reading.NotOfCredit();
		}
		Matcher purchase = PURCHASE.matcher(line);
		return purchase.matches() ? purchase(purchase) : new Reading.Unknown();
	}

	private static Reading purchase(Matcher found) {
		BigDecimal amount = new BigDecimal(found.group("amount").replace(",", ""));
		LocalDateTime operatedAt = moment(found);
		String merchant = found.group("merchant");
		if (operatedAt == null || amount.signum() == 0 || amount.compareTo(MAX_AMOUNT) > 0
				|| !NAME.matcher(merchant).find()) {
			return new Reading.Unknown();
		}
		return new Reading.Purchase(new PurchaseNotice(found.group("ending"), BanamexMerchant.clean(merchant), amount,
				operatedAt, found.group("auth"), BanamexMerchant.looksLikeCash(merchant)));
	}

	/** Null if that moment does not exist. */
	private static LocalDateTime moment(Matcher found) {
		String year = found.group("year");
		try {
			return LocalDateTime.parse(found.group("date") + (year.length() == 2 ? "20" + year : year) + " "
					+ found.group("time").replaceAll(" +", " "), FORMAT);
		}
		catch (DateTimeException ex) {
			return null;
		}
	}

}
