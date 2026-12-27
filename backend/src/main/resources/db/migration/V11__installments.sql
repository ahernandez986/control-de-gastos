-- Interest-free installments. Only the term is stored: each installment is calculated from the amount and the
-- period of the purchase (docs/adr/0014). Empty in a single payment, which is what every existing row is, and
-- what the previous version still records while Render replaces it.

ALTER TABLE transactions
    ADD COLUMN installments INTEGER,
    ADD CONSTRAINT transactions_installments_known CHECK (installments IN (3, 6, 9, 12, 18, 24)),
    ADD CONSTRAINT transactions_only_purchases_in_installments CHECK (installments IS NULL OR type = 'PURCHASE');
