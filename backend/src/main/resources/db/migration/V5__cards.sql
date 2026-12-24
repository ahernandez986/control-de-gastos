-- Tables of the cards module. As in V3, the application creates the identifiers and the dates.
-- user_id has no foreign key, because each module deletes its own rows (docs/adr/0011). The composite
-- keys keep the rules and the cards with the user of their account.
-- No period is stored (docs/adr/0014). The unique constraints are the only indexes needed: they
-- start with the column that finds the rows of a user or of an account, which has at most 20 cards.

CREATE TABLE credit_accounts
(
    id                  UUID PRIMARY KEY,
    user_id             UUID NOT NULL,
    -- One per form of the app, so that a retry does not create another account.
    request_id          UUID NOT NULL,
    bank                TEXT NOT NULL,
    alias               TEXT NOT NULL,
    notification_ending TEXT,
    spending_limit      NUMERIC(12, 2),
    starts_on           DATE NOT NULL,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT credit_accounts_user_id_request_id_key UNIQUE (user_id, request_id),
    CONSTRAINT credit_accounts_id_user_id_key UNIQUE (id, user_id),
    CONSTRAINT credit_accounts_bank_known CHECK (bank IN ('BANAMEX', 'BANORTE')),
    CONSTRAINT credit_accounts_alias_length CHECK (char_length(alias) BETWEEN 1 AND 30),
    -- Only the notifications of Banorte show the account.
    CONSTRAINT credit_accounts_only_banorte_has_ending
        CHECK ((bank = 'BANORTE') = (notification_ending IS NOT NULL)),
    CONSTRAINT credit_accounts_notification_ending_format CHECK (notification_ending ~ '^[0-9]{4}$'),
    CONSTRAINT credit_accounts_spending_limit_positive CHECK (spending_limit > 0)
);

CREATE TABLE cutoff_rules
(
    id           UUID PRIMARY KEY,
    user_id      UUID NOT NULL,
    account_id   UUID NOT NULL,
    from_period  INTEGER NOT NULL,
    first_month  DATE NOT NULL,
    cutoff_day   INTEGER NOT NULL,
    cutoff_type  TEXT NOT NULL,
    payment_days INTEGER NOT NULL,
    CONSTRAINT cutoff_rules_account_of_user
        FOREIGN KEY (account_id, user_id) REFERENCES credit_accounts (id, user_id) ON DELETE CASCADE,
    CONSTRAINT cutoff_rules_account_id_from_period_key UNIQUE (account_id, from_period),
    CONSTRAINT cutoff_rules_from_period_positive CHECK (from_period >= 1),
    CONSTRAINT cutoff_rules_first_month_is_a_month CHECK (extract(DAY FROM first_month) = 1),
    CONSTRAINT cutoff_rules_cutoff_day_range CHECK (cutoff_day BETWEEN 1 AND 31),
    CONSTRAINT cutoff_rules_cutoff_type_known
        CHECK (cutoff_type IN ('PREVIOUS_BUSINESS_DAY', 'NEXT_BUSINESS_DAY')),
    CONSTRAINT cutoff_rules_payment_days_range CHECK (payment_days BETWEEN 1 AND 60)
);

CREATE TABLE cards
(
    id         UUID PRIMARY KEY,
    user_id    UUID NOT NULL,
    account_id UUID NOT NULL,
    ending     TEXT NOT NULL,
    type       TEXT NOT NULL,
    alias      TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT cards_account_of_user
        FOREIGN KEY (account_id, user_id) REFERENCES credit_accounts (id, user_id) ON DELETE CASCADE,
    CONSTRAINT cards_account_id_ending_key UNIQUE (account_id, ending),
    CONSTRAINT cards_ending_format CHECK (ending ~ '^[0-9]{3,4}$'),
    CONSTRAINT cards_type_known CHECK (type IN ('PHYSICAL', 'VIRTUAL', 'ADDITIONAL')),
    CONSTRAINT cards_alias_length CHECK (char_length(alias) BETWEEN 1 AND 30)
);
