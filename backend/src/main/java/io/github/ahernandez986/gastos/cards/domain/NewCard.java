package io.github.ahernandez986.gastos.cards.domain;

/** @param alias null if the person gave it none */
public record NewCard(String ending, CardType type, Alias alias) {

	public NewCard {
		InvalidAccountException.require(ending != null && type != null);
	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "NewCard";
	}

}
