package io.github.ahernandez986.gastos.cards.domain;

import java.text.Normalizer;
import java.util.regex.Pattern;

import io.github.ahernandez986.gastos.cards.domain.InvalidAccountException.Reason;

/**
 * The name that a person gives to an account or a card. It is the only free text, so it cannot hold
 * what is never stored: a card number or its expiry date. Stored names come back through here, so a
 * stricter rule needs a migration.
 */
public record Alias(String value) {

	public static final int MAX_LENGTH = 30;

	/** An ending has up to 4, so it is allowed. */
	private static final int MAX_DIGITS = 4;

	/** No control characters or line breaks, and no half of a surrogate pair, which cannot be stored. */
	private static final Pattern PRINTABLE = Pattern.compile("[^\\p{Cc}\\p{Cs}\\p{Zl}\\p{Zp}]+");

	/** Signs between two numbers, such as / or --, with or without spaces. */
	private static final String SIGNS = "\\s*[^\\p{L}0-9\\s][^\\p{L}0-9]*";

	/** Such as 05/28, 5-2028, 05 28 or 28/05. Without a separator it looks like an ending. */
	private static final Pattern EXPIRY = Pattern.compile("(?<![0-9])(?:(?:0?[1-9]|1[0-2])" + SIGNS
			+ "(?:20)?[0-9]{2}|(?:0[1-9]|1[0-2])\\s+(?:20)?[0-9]{2}|[0-9]{2}(?:" + SIGNS
			+ "|\\s+)(?:0[1-9]|1[0-2]))(?![0-9])");

	public Alias {
		InvalidAccountException.require(value != null);
		value = value.strip();
		InvalidAccountException.require(
				value.codePointCount(0, value.length()) <= MAX_LENGTH && PRINTABLE.matcher(value).matches());
		// Digits of other alphabets or styles, such as the full-width ones, count too.
		String digits = asciiDigits(Normalizer.normalize(value, Normalizer.Form.NFKC));
		if (digits.chars().filter(c -> c >= '0' && c <= '9').count() > MAX_DIGITS || EXPIRY.matcher(digits).find()) {
			throw new InvalidAccountException(Reason.ALIAS_NOT_ALLOWED);
		}
	}

	private static String asciiDigits(String text) {
		StringBuilder ascii = new StringBuilder();
		text.codePoints().forEach(c -> {
			if (Character.isDigit(c)) {
				ascii.append(Character.digit(c, 10));
			}
			// Such as the ones inside a black circle, which are not digits for Java.
			else if (Character.getType(c) == Character.OTHER_NUMBER) {
				ascii.append(Math.max(0, Character.getNumericValue(c)));
			}
			else {
				ascii.appendCodePoint(c);
			}
		});
		return ascii.toString();
	}

	/** Records print their fields, and people can write anything here. */
	@Override
	public String toString() {
		return "Alias";
	}

}
