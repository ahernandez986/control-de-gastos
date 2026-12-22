package io.github.ahernandez986.gastos.auth.application;

import io.github.ahernandez986.gastos.auth.domain.AccessTokenClaims;

/** Turns the claims into the signed token that the app sends with every request. */
public interface AccessTokenSigner {

	String sign(AccessTokenClaims claims);

}
