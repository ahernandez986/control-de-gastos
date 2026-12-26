package io.github.ahernandez986.gastos.transactions.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

import io.github.ahernandez986.gastos.transactions.domain.FieldChange.Field;

/**
 * What a person bought with an account, or what they got back.
 *
 * @param cardId null if they did not say it, which only some accounts allow
 * @param amount in pesos, always with 2 decimals
 * @param date in Mexico City
 * @param category null if nobody chose one, or if it is a refund that uses the one of its purchase
 */
public record Movement(UUID accountId, UUID cardId, BigDecimal amount, Merchant merchant, LocalDate date,
		Category category) {

	private static final BigDecimal MIN = new BigDecimal("0.01");

	private static final BigDecimal MAX = new BigDecimal("9999999.99");

	public Movement {
		InvalidMovementException.require(accountId != null && amount != null && merchant != null && date != null);
		InvalidMovementException
			.require(amount.scale() <= 2 && amount.compareTo(MIN) >= 0 && amount.compareTo(MAX) <= 0);
		// So that two equal amounts are always equal records.
		amount = amount.setScale(2, RoundingMode.UNNECESSARY);
	}

	/** Only the fields that are different in the other one. */
	public List<FieldChange> changesTo(Movement edited) {
		return Stream
			.of(new FieldChange(Field.ACCOUNT, text(accountId), text(edited.accountId)),
					new FieldChange(Field.CARD, text(cardId), text(edited.cardId)),
					new FieldChange(Field.AMOUNT, amount.toPlainString(), edited.amount.toPlainString()),
					new FieldChange(Field.MERCHANT, merchant.value(), edited.merchant.value()),
					new FieldChange(Field.DATE, text(date), text(edited.date)),
					new FieldChange(Field.CATEGORY, text(category), text(edited.category)))
			.filter(change -> !Objects.equals(change.oldValue(), change.newValue()))
			.toList();
	}

	private static String text(Object value) {
		return value == null ? null : value.toString();
	}

	/** Records print their fields, and these are personal data. */
	@Override
	public String toString() {
		return "Movement";
	}

}
