-- Refunds. The amount stays positive, and the type says that it is subtracted. The default covers the rows
-- that already exist, and the ones that the previous version still records while Render replaces it.

ALTER TABLE transactions
    ADD COLUMN type TEXT NOT NULL DEFAULT 'PURCHASE',
    -- The purchase of a refund. Empty if nobody said which one.
    ADD COLUMN purchase_id UUID,
    ADD CONSTRAINT transactions_type_known CHECK (type IN ('PURCHASE', 'REFUND')),
    -- A refund with a purchase has its category, so it keeps none of its own.
    ADD CONSTRAINT transactions_only_refunds_linked
        CHECK (purchase_id IS NULL OR (type = 'REFUND' AND category IS NULL)),
    -- Without a cascade: a purchase with refunds is not deleted alone. Deleting a user deletes both in one
    -- statement, and the key is checked at its end.
    ADD CONSTRAINT transactions_purchase_of_user
        FOREIGN KEY (purchase_id, user_id) REFERENCES transactions (id, user_id);

-- The refunds of a purchase.
CREATE INDEX transactions_purchase_id_idx ON transactions (purchase_id) WHERE purchase_id IS NOT NULL;
