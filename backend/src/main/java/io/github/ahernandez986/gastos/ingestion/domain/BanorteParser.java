package io.github.ahernandez986.gastos.ingestion.domain;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.ahernandez986.gastos.ingestion.domain.PurchaseNotice.Type;

/** Reads the notifications of Banorte, whose format is in docs/PROYECTO.md, section 5. */
public final class BanorteParser {

	/** Only in pesos: a text with another currency stays unknown. */
	private static final Pattern PURCHASE = Pattern
		.compile("Realizaste una COMPRA con tu tarjeta \\*+ ?(?<ending>\\d{4}) en (?<merchant>\\S.*?) de "
				+ NoticeAmount.PATTERN + " ?M\\.N\\.(?<rest>.*)");

	private static final Pattern MOMENT = Pattern
		.compile(" el (?<day>\\d{2})/(?<month>\\p{L}{3})/(?<year>\\d{4}) a las (?<time>\\d{2}:\\d{2}:\\d{2})\\.?");

	/** The same, cut at any point before the seconds end. */
	private static final Pattern CUT_MOMENT = Pattern
		.compile(" ?(?:el?)?(?: [\\d\\p{L}/]{0,11}(?: a?(?: l?a?s?(?: [\\d:]{0,7})?)?)?)? ?(?:…|\\.{3})?");

	private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}]");

	/** Java writes some of them in another way, which also changes with its version. */
	private static final List<String> MONTHS = List.of("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep",
			"oct", "nov", "dic");

	public Reading read(NotificationText text) {
		// The name of a store can be split between two lines.
		Matcher found = PURCHASE.matcher(text.value().replaceAll("[\\h\\v]+", " "));
		if (!found.matches()) {
			return new Reading.Unknown();
		}
		BigDecimal amount = NoticeAmount.read(found.group("amount"));
		String merchant = found.group("merchant");
		Matcher moment = MOMENT.matcher(found.group("rest"));
		LocalDateTime operatedAt = moment.matches() ? read(moment) : null;
		boolean cut = operatedAt == null && CUT_MOMENT.matcher(found.group("rest")).matches();
		if (amount == null || (operatedAt == null && !cut) || !NAME.matcher(merchant).find()) {
			return new Reading.Unknown();
		}
		return new Reading.Purchase(
				new PurchaseNotice(Type.PURCHASE, found.group("ending"), merchant, amount, operatedAt, null, false));
	}

	/** Null if that moment does not exist. */
	private static LocalDateTime read(Matcher moment) {
		try {
			// A month that is not in the list is the month 0.
			return LocalDateTime.of(LocalDate.of(Integer.parseInt(moment.group("year")),
					MONTHS.indexOf(moment.group("month").toLowerCase(Locale.ROOT)) + 1,
					Integer.parseInt(moment.group("day"))), LocalTime.parse(moment.group("time")));
		}
		catch (DateTimeException ex) {
			return null;
		}
	}

}
