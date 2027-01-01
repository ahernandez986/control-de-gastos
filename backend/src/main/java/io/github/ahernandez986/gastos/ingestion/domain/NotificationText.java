package io.github.ahernandez986.gastos.ingestion.domain;

import java.util.regex.Pattern;

/** The message of a notification, as the phone sent it but without the name of the person, nor what the database cannot store. */
public record NotificationText(String value) {

	public static final int MAX_LENGTH = 1000;

	private static final Pattern NOT_STORABLE = Pattern.compile("[\\p{Cc}\\p{Cs}&&[^\\n\\r\\t]]");

	/**
	 * With doubt it is an amount: what has none is lost, because it is not even stored. The integer of an
	 * amount can go without a mark only next to its currency, or every security code would be one.
	 */
	private static final Pattern AMOUNT = Pattern
		.compile("\\$ {0,3}\\d|\\d[.,]\\d{2}(?!\\d)|\\d,\\d{3}(?!\\d)|\\d {0,3}(?:MXN|USD|EUR|M\\.? ?N\\b|pesos|d[oó]lares|euros)"
				+ "|\\b(?:MXN|USD|EUR) {0,3}\\d", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	private static final Pattern MOMENT = Pattern.compile("\\d{2}/(?:\\d{2}|\\p{L}{3})/\\d{2,4}\\s{1,3}(?:a las\\s{1,3})?\\d{2}:\\d{2}:\\d{2}");

	/** @throws IllegalArgumentException without the text, which is personal */
	public NotificationText {
		if (value == null || value.length() > MAX_LENGTH) {
			throw new IllegalArgumentException("Missing or too long");
		}
		value = Greeting.remove(NOT_STORABLE.matcher(value).replaceAll("")).strip();
	}

	/** Without any, it is usually advertising or a security code. */
	public boolean hasAmount() {
		return AMOUNT.matcher(value.replaceAll("\\h", " ")).find();
	}

	/** With the second of the operation, the same text again is a resend. */
	public boolean hasMoment() {
		return MOMENT.matcher(value.replaceAll("\\h", " ")).find();
	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "NotificationText";
	}

}
