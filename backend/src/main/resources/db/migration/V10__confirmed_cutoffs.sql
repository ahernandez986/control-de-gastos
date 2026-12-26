-- The real cutoffs and the purchases moved by hand. Both keep the number of a period, which never changes
-- even if its dates do (docs/adr/0014).

-- Only the cutoffs that a person confirmed with the bank statement. The others are calculated.
CREATE TABLE statement_cutoffs
(
    user_id    UUID NOT NULL,
    account_id UUID NOT NULL,
    period     INTEGER NOT NULL,
    cutoff     DATE NOT NULL,
    CONSTRAINT statement_cutoffs_pkey PRIMARY KEY (account_id, period),
    CONSTRAINT statement_cutoffs_account_of_user
        FOREIGN KEY (account_id, user_id) REFERENCES credit_accounts (id, user_id) ON DELETE CASCADE,
    CONSTRAINT statement_cutoffs_period_positive CHECK (period >= 1)
);

ALTER TABLE transactions
    -- Empty if it counts in the period of its date.
    ADD COLUMN moved_to_period INTEGER,
    ADD CONSTRAINT transactions_moved_to_period_positive CHECK (moved_to_period >= 1);
