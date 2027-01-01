package io.github.ahernandez986.gastos.transactions.domain;

import java.time.Instant;
import java.util.List;

import io.github.ahernandez986.gastos.transactions.domain.FieldChange.Field;

/**
 * What a movement teaches about the category of its merchant.
 *
 * @param merchantKey the normalized merchant, or null in the movements from before this existed
 * @param fromBank whether it is the name that the bank wrote, which stays if the person renames the purchase
 * @param chosenAt when the person chose the category, or chose to have none. Null if nobody did
 */
public record CategoryChoice(String merchantKey, boolean fromBank, Instant chosenAt) {

	/**
	 * @param bankMerchant how the bank wrote it, or null if it did not come from a notification
	 * @param byPerson false if the category was inherited. Leaving it empty is not a choice either
	 */
	public static CategoryChoice ofNew(Movement movement, String bankMerchant, boolean byPerson, Instant now) {
		return new CategoryChoice(Merchant.normalized(bankMerchant == null ? movement.merchant().value() : bankMerchant),
				bankMerchant != null, byPerson && movement.category() != null ? now : null);
	}

	/** Removing the category is also a choice. */
	public CategoryChoice after(List<FieldChange> changes, Movement edited, Instant now) {
		boolean chosen = changes.stream().anyMatch(change -> change.field() == Field.CATEGORY);
		return new CategoryChoice(fromBank ? merchantKey : Merchant.normalized(edited.merchant().value()), fromBank,
				chosen ? now : chosenAt);
	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "CategoryChoice";
	}

}
