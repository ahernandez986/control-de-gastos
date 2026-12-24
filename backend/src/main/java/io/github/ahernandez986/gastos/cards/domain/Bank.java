package io.github.ahernandez986.gastos.cards.domain;

/** The banks that the application knows, and what their notifications and statements look like. */
public enum Bank {

	/** Its notifications show the ending of the card. */
	BANAMEX(3, CutoffType.PREVIOUS_BUSINESS_DAY),

	/** Its notifications show the ending of the account, whatever the card (docs/PROYECTO.md, section 6). */
	BANORTE(4, CutoffType.NEXT_BUSINESS_DAY);

	private final int endingDigits;

	private final CutoffType cutoffType;

	Bank(int endingDigits, CutoffType cutoffType) {
		this.endingDigits = endingDigits;
		this.cutoffType = cutoffType;
	}

	public CutoffType cutoffType() {
		return cutoffType;
	}

	boolean isEnding(String text) {
		return text != null && text.length() == endingDigits
				&& text.chars().allMatch(digit -> digit >= '0' && digit <= '9');
	}

}
