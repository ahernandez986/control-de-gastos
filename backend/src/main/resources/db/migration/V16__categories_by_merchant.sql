-- The category of a purchase that arrives alone: the last one that the person chose for its merchant. There is
-- no table of rules, so deleting the purchases forgets it. The rows that already exist, and the ones that the
-- previous version still records while Render replaces it, teach nothing until someone edits them, and
-- then with the name that they have.

ALTER TABLE transactions
    -- The normalized name of the store, which the application calculates.
    ADD COLUMN merchant_key TEXT,
    -- Whether that name is the one of the bank, so that renaming the purchase does not change it.
    ADD COLUMN from_bank BOOLEAN NOT NULL DEFAULT FALSE,
    -- When the person chose the category, or that there is none. Empty if nobody did, also if it was inherited.
    ADD COLUMN category_chosen_at TIMESTAMP WITH TIME ZONE,
    ADD CONSTRAINT transactions_bank_has_merchant_key CHECK (NOT from_bank OR merchant_key IS NOT NULL);

-- The last choice of a user for a merchant (docs/adr/0016).
CREATE INDEX transactions_chosen_category_idx ON transactions (user_id, merchant_key, category_chosen_at DESC)
    WHERE category_chosen_at IS NOT NULL AND type = 'PURCHASE';
