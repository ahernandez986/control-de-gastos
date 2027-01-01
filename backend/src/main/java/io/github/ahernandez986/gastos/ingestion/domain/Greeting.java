package io.github.ahernandez986.gastos.ingestion.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The start of a notification of Banorte, with the full name of the person. Nothing says where a name ends, so
 * with doubt it removes more.
 */
final class Greeting {

	private static final Pattern HELLO = Pattern.compile("[\\s¡]*Hola\\b[\\s\\u00a0,.:;!]*", Pattern.CASE_INSENSITIVE);

	/** The start of the only message that is known. */
	private static final Pattern MESSAGE = Pattern.compile("\\bRealizaste\\b");

	/** Every group is possessive, so a long text never fills the stack. */
	private static final String NAME_WORDS = "(?:(?:\\p{Lu}[\\p{L}\\p{M}'’-]*+|(?:de|del|la|las|los|y)(?!\\p{L}))[\\h,.:;!]*+)++";

	private static final String LINE_END = "(?>\\r\\n|\\v)";

	/** A name has no digits, so nothing with an amount is lost. A long one can take several lines. */
	private static final Pattern LINES = Pattern
		.compile("[^\\d$\\v]*" + LINE_END + "(?:\\h*" + NAME_WORDS + LINE_END + ")*+");

	/** In a single line: the words in capitals, or else the ones that start with one. */
	private static final Pattern CAPITALS = Pattern
		.compile("(?:(?:(?:de|del|la|las|los|y)\\h++)*+\\p{Lu}[\\p{Lu}\\p{M}'’-]*+(?![\\p{L}\\d])[\\h,.:;!]*+)++");

	private static final Pattern NAMES = Pattern.compile(NAME_WORDS);

	private Greeting() {
	}

	static String remove(String text) {
		Matcher hello = HELLO.matcher(text);
		if (!hello.lookingAt()) {
			return text;
		}
		String rest = text.substring(hello.end());
		Matcher message = MESSAGE.matcher(rest);
		if (message.find() && rest.substring(0, message.start()).chars().noneMatch(Character::isDigit)) {
			return rest.substring(message.start());
		}
		for (Pattern name : new Pattern[] { LINES, CAPITALS, NAMES }) {
			Matcher found = name.matcher(rest);
			if (found.lookingAt()) {
				return rest.substring(found.end());
			}
		}
		return rest;
	}

}
