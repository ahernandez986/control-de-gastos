package io.github.ahernandez986.gastos.transactions.application;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import io.github.ahernandez986.gastos.cards.AccountDays;
import io.github.ahernandez986.gastos.cards.AccountDays.AccountDay;
import io.github.ahernandez986.gastos.cards.AccountDays.AccountPeriod;
import io.github.ahernandez986.gastos.transactions.application.TransactionConflictException.Reason;
import io.github.ahernandez986.gastos.transactions.domain.InvalidMovementException;
import io.github.ahernandez986.gastos.transactions.domain.Movement;
import org.springframework.stereotype.Component;

/** What an account asks of its movements, when they are recorded and when they are edited. */
@Component
class MovementRules {

	static final ZoneId ZONE = ZoneId.of("America/Mexico_City");

	private final AccountDays accounts;

	MovementRules(AccountDays accounts) {
		this.accounts = accounts;
	}

	/**
	 * @param allowArchived whether it was already in that account
	 * @return the number of the period that it counts in
	 * @throws AccountNotFoundException if the account or the card is not of the user
	 * @throws TransactionConflictException if that account does not take it
	 */
	int check(UUID userId, Movement movement, LocalDate today, boolean allowArchived) {
		// Before looking for its period, which goes through every month until that day.
		if (movement.date().isAfter(today)) {
			throw new TransactionConflictException(Reason.DATE_OUT_OF_RANGE);
		}
		AccountDay account = find(userId, movement);
		requireCard(account, movement.cardId());
		if (account.archived() && !allowArchived) {
			throw new TransactionConflictException(Reason.ACCOUNT_ARCHIVED);
		}
		if (account.periodNumber() == null) {
			throw new TransactionConflictException(Reason.DATE_OUT_OF_RANGE);
		}
		return account.periodNumber();
	}

	/** Of a movement that is already stored. */
	int periodNumberOf(UUID userId, Movement movement) {
		return find(userId, movement).periodNumber();
	}

	/** Of a movement that is already stored. */
	AccountPeriod periodOf(UUID userId, Movement movement, LocalDate today) {
		return accounts.findPeriod(userId, movement.accountId(), periodNumberOf(userId, movement), today)
			.orElseThrow(AccountNotFoundException::new);
	}

	private AccountDay find(UUID userId, Movement movement) {
		return accounts.find(userId, movement.accountId(), movement.date()).orElseThrow(AccountNotFoundException::new);
	}

	private static void requireCard(AccountDay account, UUID cardId) {
		if (cardId == null && account.needsCard()) {
			throw new InvalidMovementException(InvalidMovementException.Reason.INVALID_DATA);
		}
		if (cardId != null && !account.cards().contains(cardId)) {
			throw new AccountNotFoundException();
		}
	}

}
