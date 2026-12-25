-- To edit and delete transactions. The default covers the rows that already exist, and the ones that the
-- previous version still records while Render replaces it.

ALTER TABLE transactions
    -- Grows with every edit, so that one never overwrites another.
    ADD COLUMN version INTEGER NOT NULL DEFAULT 1,
    ADD CONSTRAINT transactions_version_positive CHECK (version >= 1),
    ADD CONSTRAINT transactions_id_user_id_key UNIQUE (id, user_id);

-- What each edit changed, one row per field. It goes with its transaction, and the composite key keeps
-- both with the same user.
CREATE TABLE transaction_changes
(
    id             UUID PRIMARY KEY,
    user_id        UUID NOT NULL,
    transaction_id UUID NOT NULL,
    -- The one that the edit created.
    version        INTEGER NOT NULL,
    field          TEXT NOT NULL,
    old_value      TEXT,
    new_value      TEXT,
    changed_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT transaction_changes_transaction_of_user
        FOREIGN KEY (transaction_id, user_id) REFERENCES transactions (id, user_id) ON DELETE CASCADE,
    CONSTRAINT transaction_changes_transaction_id_version_field_key UNIQUE (transaction_id, version, field),
    CONSTRAINT transaction_changes_version_after_the_first CHECK (version >= 2),
    CONSTRAINT transaction_changes_field_known
        CHECK (field IN ('ACCOUNT', 'CARD', 'AMOUNT', 'MERCHANT', 'DATE', 'CATEGORY')),
    CONSTRAINT transaction_changes_only_some_fields_empty
        CHECK (field IN ('CARD', 'CATEGORY') OR (old_value IS NOT NULL AND new_value IS NOT NULL)),
    CONSTRAINT transaction_changes_value_changed CHECK (old_value IS DISTINCT FROM new_value),
    CONSTRAINT transaction_changes_value_length
        CHECK (char_length(old_value) <= 60 AND char_length(new_value) <= 60)
);

-- The edits of a user in a day.
CREATE INDEX transaction_changes_user_id_changed_at_idx ON transaction_changes (user_id, changed_at);
