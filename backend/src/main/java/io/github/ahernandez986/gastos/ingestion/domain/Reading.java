package io.github.ahernandez986.gastos.ingestion.domain;

/** What a parser understood of a notification. */
public sealed interface Reading {

	/** Or the cancellation of one. */
	record Purchase(PurchaseNotice notice) implements Reading {
	}

	/** Recognized with certainty, and not of a credit card. */
	record NotOfCredit() implements Reading {
	}

	record Unknown() implements Reading {
	}

}
