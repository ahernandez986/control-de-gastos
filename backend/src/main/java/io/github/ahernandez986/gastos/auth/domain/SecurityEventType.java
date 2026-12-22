package io.github.ahernandez986.gastos.auth.domain;

/** What the user can see in the Security screen. Each task adds the types that it records. */
public enum SecurityEventType {

	SIGNED_IN, SIGNED_OUT, SESSION_REVOKED, REFRESH_REUSE_DETECTED, EMAIL_REMOVED

}
