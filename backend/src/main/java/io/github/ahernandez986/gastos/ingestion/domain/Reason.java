package io.github.ahernandez986.gastos.ingestion.domain;

/** Why a notification waits for the person. */
public enum Reason {

	/** Saved, and nobody has read it yet: either it is being read now or that failed. */
	NOT_READ,

	UNKNOWN_TEXT, UNKNOWN_CARD,

	/** The same ending in several accounts, and nothing says which one. */
	SEVERAL_CARDS,

	ACCOUNT_ARCHIVED, DATE_OUT_OF_RANGE, POSSIBLE_WITHDRAWAL, INVALID_DATA, DAILY_LIMIT_REACHED,

	/** Without it, nothing tells a resend from another purchase. */
	MISSING_TIME,

	/** Of a cancellation: nothing says which purchase it was, or it would no longer match its refunds. */
	PURCHASE_NOT_FOUND, SEVERAL_PURCHASES, PURCHASE_WITH_REFUNDS

}
