-- To edit, archive and replace accounts and cards. The defaults cover the rows that already exist, and
-- the ones that the previous version still creates while Render replaces it.

ALTER TABLE credit_accounts
    -- Grows with every change of the account or its cards, so that an edit never overwrites another one.
    ADD COLUMN version  INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT credit_accounts_version_positive CHECK (version >= 1);

ALTER TABLE cards
    ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
