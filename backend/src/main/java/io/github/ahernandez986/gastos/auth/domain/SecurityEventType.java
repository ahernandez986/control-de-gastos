package io.github.ahernandez986.gastos.auth.domain;

/** What the user can see in the Security screen, except for a deleted account, which nobody can. */
public enum SecurityEventType {

	SIGNED_IN, SIGNED_OUT, SESSION_REVOKED, REFRESH_REUSE_DETECTED, EMAIL_REMOVED, REAUTHENTICATED,

	CAPTURE_TOKEN_CREATED, CAPTURE_TOKEN_REVOKED,

	ACCOUNT_DELETED

}
