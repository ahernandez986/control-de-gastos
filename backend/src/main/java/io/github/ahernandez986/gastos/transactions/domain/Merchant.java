package io.github.ahernandez986.gastos.transactions.domain;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

import io.github.ahernandez986.gastos.transactions.domain.InvalidMovementException.Reason;

/**
 * Where a purchase was made, as the person writes it. It is free text, so it cannot hold the number of a
 * card. Stored names come back through here, so a stricter rule needs a migration.
 */
public record Merchant(String value) {

	public static final int MAX_LENGTH = 60;

	/** The shortest card number has 13. The number of a store is shorter. */
	private static final int CARD_NUMBER_DIGITS = 13;

	/** No control characters or line breaks, and no half of a surrogate pair, which cannot be stored. */
	private static final Pattern PRINTABLE = Pattern.compile("[^\\p{Cc}\\p{Cs}\\p{Zl}\\p{Zp}]+");

	/** Something that can be seen: a space without width is not a name. */
	private static final Pattern VISIBLE = Pattern.compile("[\\p{L}\\p{N}\\p{P}\\p{S}]");

	public Merchant {
		InvalidMovementException.require(value != null);
		value = value.strip();
		InvalidMovementException.require(
				value.codePointCount(0, value.length()) <= MAX_LENGTH && PRINTABLE.matcher(value).matches());
		InvalidMovementException.require(VISIBLE.matcher(value).find());
		if (digits(value) >= CARD_NUMBER_DIGITS) {
			throw new InvalidMovementException(Reason.MERCHANT_NOT_ALLOWED);
		}
	}

	/** So that the same store written in two ways is equal: without accents, lowercase or repeated spaces. */
	public static String normalized(String name) {
		return Normalizer.normalize(name, Normalizer.Form.NFKD)
			.replaceAll("\\p{M}+", "")
			.strip()
			.replaceAll("\\s+", " ")
			.toUpperCase(Locale.ROOT);
	}

	/** Of any alphabet or style, such as the full-width ones, and whatever is between them. */
	private static int digits(String text) {
		return Normalizer.normalize(text, Normalizer.Form.NFKC).codePoints().map(Merchant::digitsIn).sum();
	}

	private static int digitsIn(int c) {
		if (Character.isDigit(c)) {
			return 1;
		}
		// Such as the ones inside a black circle, which are not digits for Java. One of them can be a 10.
		return Character.getType(c) == Character.OTHER_NUMBER
				? String.valueOf(Math.max(0, Character.getNumericValue(c))).length() : 0;
	}

	/** Records print their fields, and people can write anything here. */
	@Override
	public String toString() {
		return "Merchant";
	}

}
