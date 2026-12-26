package io.github.ahernandez986.gastos.transactions.domain;

/**
 * What an edit did to one field of a movement.
 *
 * @param oldValue null if it was empty
 * @param newValue null if it is empty now
 */
public record FieldChange(Field field, String oldValue, String newValue) {

	public enum Field {

		ACCOUNT, CARD, AMOUNT, MERCHANT, DATE, CATEGORY

	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "FieldChange";
	}

}
