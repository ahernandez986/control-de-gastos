package io.github.ahernandez986.gastos.ingestion.domain;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.ahernandez986.gastos.ingestion.domain.PurchaseNotice.Type;

/** Reads the notifications of Banamex, whose format is in docs/PROYECTO.md, section 5. */
public final class BanamexParser {

	private static final String MOMENT = " +el +(?<date>\\d{2}/\\d{2}/)(?<year>\\d{4}|\\d{2}) +(?<time>\\d{2}:\\d{2}:\\d{2} +[AP]M)";

	private static final String LAST_PART = "\\. +Auto\\. +(?<number>\\d{1,20})\\.?";

	/** The only product seen so far. A text with another one stays unknown. */
	private static final String CARD = "CLASICA BANAMEX(?: +ADICIONAL)? *(?<ending>\\d{3})";

	private static final Pattern PURCHASE = Pattern
		.compile("Retiro/Compra +(?<merchant>\\S.*?)(?: +-)? +" + CARD + " +monto +" + NoticeAmount.PATTERN
				+ MOMENT + LAST_PART);

	/** Without an authorization, and it can leave out that the card is an additional one. */
	private static final Pattern CANCELLATION = Pattern.compile("CANCELADA compra por +" + NoticeAmount.PATTERN
			+ " +con su tarjeta +" + CARD + " +en +(?<merchant>\\S.*?)" + MOMENT + "\\.?");

	private static final Pattern CHECKING_ACCOUNT = Pattern
		.compile("Retiro/Compra +Cheques +M\\.N\\. *\\d{3,4} +monto +" + NoticeAmount.PATTERN + MOMENT + LAST_PART);

	private static final Pattern DEPOSIT = Pattern.compile("Dep[oó]sito +\\S.*? +monto +" + NoticeAmount.PATTERN + MOMENT + ".*");

	private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}]");

	private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd/MM/uuuu hh:mm:ss a", Locale.ENGLISH)
		.withResolverStyle(ResolverStyle.STRICT);

	public Reading read(NotificationText text) {
		String line = text.value().replaceAll("[\\h\\v]", " ");
		if (CHECKING_ACCOUNT.matcher(line).matches() || DEPOSIT.matcher(line).matches()) {
			return new Reading.NotOfCredit();
		}
		Matcher purchase = PURCHASE.matcher(line);
		if (purchase.matches()) {
			return read(Type.PURCHASE, purchase, purchase.group("number"));
		}
		Matcher cancellation = CANCELLATION.matcher(line);
		return cancellation.matches() ? read(Type.CANCELLATION, cancellation, null) : new Reading.Unknown();
	}

	private static Reading read(Type type, Matcher found, String number) {
		BigDecimal amount = NoticeAmount.read(found.group("amount"));
		LocalDateTime operatedAt = moment(found);
		String merchant = found.group("merchant");
		if (operatedAt == null || amount == null || !NAME.matcher(merchant).find()) {
			return new Reading.Unknown();
		}
		return new Reading.Purchase(new PurchaseNotice(type, found.group("ending"), BanamexMerchant.clean(merchant),
				amount, operatedAt, number, type == Type.PURCHASE && BanamexMerchant.looksLikeCash(merchant)));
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
