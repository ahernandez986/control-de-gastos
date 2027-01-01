package io.github.ahernandez986.gastos.ingestion.domain;

import java.math.BigDecimal;

/** How both banks write an amount in pesos. */
final class NoticeAmount {

	static final String PATTERN = "\\$ ?(?<amount>\\d{1,3}(?:,\\d{3}){0,3}\\.\\d{2}|\\d{1,10}\\.\\d{2})";

	private static final BigDecimal MAX = new BigDecimal("9999999.99");

	private NoticeAmount() {
	}

	/** Null if no movement can have it. */
	static BigDecimal read(String text) {
		BigDecimal amount = new BigDecimal(text.replace(",", ""));
		return amount.signum() == 0 || amount.compareTo(MAX) > 0 ? null : amount;
	}

}
