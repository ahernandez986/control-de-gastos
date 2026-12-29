-- The token that Shortcuts uses to send notifications. The key allows only one per user, so a new one
-- replaces the previous one, and revoking it deletes the row. docs/adr/0017-token-de-captura.md
CREATE TABLE ingestion_tokens
(
    user_id      UUID PRIMARY KEY REFERENCES users ON DELETE CASCADE,
    token_hash   BYTEA NOT NULL,
    device_name  TEXT NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    last_used_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT ingestion_tokens_hash_length CHECK (octet_length(token_hash) = 32),
    CONSTRAINT ingestion_tokens_hash_key UNIQUE (token_hash),
    CONSTRAINT ingestion_tokens_device_name_length CHECK (char_length(device_name) BETWEEN 1 AND 60)
);

ALTER TABLE security_events
    DROP CONSTRAINT security_events_type_known,
    ADD CONSTRAINT security_events_type_known
        CHECK (type IN ('SIGNED_IN', 'SIGNED_OUT', 'SESSION_REVOKED', 'REFRESH_REUSE_DETECTED', 'EMAIL_REMOVED',
                        'REAUTHENTICATED', 'CAPTURE_TOKEN_CREATED', 'CAPTURE_TOKEN_REVOKED', 'ACCOUNT_DELETED'));
