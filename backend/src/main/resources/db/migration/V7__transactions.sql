-- The table of the transactions module. As in V5, the application creates the identifiers and the dates.
-- No foreign keys: the accounts, the cards and the users belong to other modules, and each one deletes its
-- own rows (docs/adr/0011). The application checks the account and the card with the user locked, and an
-- account or a card with purchases is never deleted.

CREATE TABLE transactions
(
    id         UUID PRIMARY KEY,
    user_id    UUID NOT NULL,
    -- One per form of the app, so that a retry does not record another purchase.
    request_id UUID NOT NULL,
    account_id UUID NOT NULL,
    -- Banorte does not say which card was used.
    card_id    UUID,
    amount     NUMERIC(12, 2) NOT NULL,
    merchant   TEXT NOT NULL,
    -- The day of the purchase in Mexico City. Its period is calculated (docs/adr/0014).
    date       DATE NOT NULL,
    -- Empty if nobody chose one.
    category   TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT transactions_user_id_request_id_key UNIQUE (user_id, request_id),
    CONSTRAINT transactions_amount_range CHECK (amount BETWEEN 0.01 AND 9999999.99),
    CONSTRAINT transactions_merchant_length CHECK (char_length(merchant) BETWEEN 1 AND 60),
    CONSTRAINT transactions_category_known
        CHECK (category IN ('GROCERIES', 'RESTAURANTS', 'TRANSPORT', 'HEALTH', 'HOME', 'ONLINE_SHOPPING', 'CLOTHING',
                            'ENTERTAINMENT', 'SUBSCRIPTIONS', 'EDUCATION', 'TRAVEL', 'OTHER'))
);

-- The purchases of an account between two dates.
CREATE INDEX transactions_user_id_account_id_date_idx ON transactions (user_id, account_id, date);
