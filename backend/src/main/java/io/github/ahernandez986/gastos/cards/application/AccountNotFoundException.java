package io.github.ahernandez986.gastos.cards.application;

/** The user has no such account or card. It does not say whether another user does. */
public class AccountNotFoundException extends RuntimeException {

	AccountNotFoundException() {
		super("Unknown account or card");
	}

}
