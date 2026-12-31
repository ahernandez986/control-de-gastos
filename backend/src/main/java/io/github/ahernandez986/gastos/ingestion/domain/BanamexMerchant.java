package io.github.ahernandez986.gastos.ingestion.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The name of a store inside a notification of Banamex, which adds spaces and the city, sometimes joined to
 * the name. A city in capitals joined to the name stays: cutting it could also cut a real name.
 */
final class BanamexMerchant {

	/** After the padding. */
	private static final Pattern SEPARATED_CITY = Pattern.compile("(.*\\S) {2,}\\p{L}{2,4}");

	/** The cities seen so far, for the texts that arrive without the padding. */
	private static final Pattern KNOWN_CITY = Pattern.compile("(.*\\S) (?:CIU|CUA|TEP|UAU)");

	/** Such as TIENDATep: the only lowercase letters are the ones of the city. */
	private static final Pattern MIXED_CASE_CITY = Pattern.compile("(\\P{Ll}*[^\\p{Ll} ]) ?\\p{Lu}\\p{Ll}{2}");

	/** What a cash machine is probably called. No real text of one is known. */
	private static final Pattern CASH = Pattern.compile("\\bCAJERO|\\bATM\\b|RETIRO|DISPOSICI[OÓ]N|EFECTIVO",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	private BanamexMerchant() {
	}

	static String clean(String original) {
		String name = original.strip();
		for (Pattern city : new Pattern[] { SEPARATED_CITY, KNOWN_CITY, MIXED_CASE_CITY }) {
			Matcher found = city.matcher(name);
			if (found.matches()) {
				name = found.group(1);
				break;
			}
		}
		return name.replaceAll(" {2,}", " ");
	}

	static boolean looksLikeCash(String original) {
		return CASH.matcher(original).find();
	}

}
