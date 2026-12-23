package io.github.ahernandez986.gastos.cards.domain;

/** What a bank does when the cutoff day is not a business day (docs/PROYECTO.md, section 6). */
public enum CutoffType {

	/** Banamex. The payment counts from the cutoff day of the contract, even if the cutoff moved. */
	PREVIOUS_BUSINESS_DAY,

	/** Banorte. The payment counts from the real cutoff. */
	NEXT_BUSINESS_DAY

}
