-- The notifications of Banorte, and the purchases that the bank cancelled. The defaults cover the rows that
-- already exist, and the ones that the previous version still records while Render replaces it.

ALTER TABLE transactions
    -- A cancelled one stays visible, and it is in no total.
    ADD COLUMN status TEXT NOT NULL DEFAULT 'CONFIRMED',
    ADD CONSTRAINT transactions_status_known CHECK (status IN ('CONFIRMED', 'CANCELLED')),
    ADD CONSTRAINT transactions_only_purchases_cancelled CHECK (status = 'CONFIRMED' OR type = 'PURCHASE');

ALTER TABLE ingestion_events
    -- A purchase, until someone reads that it is the cancellation of one.
    ADD COLUMN type TEXT NOT NULL DEFAULT 'PURCHASE',
    ADD CONSTRAINT ingestion_events_type_known CHECK (type IN ('PURCHASE', 'CANCELLATION')),
    DROP CONSTRAINT ingestion_events_source_known,
    ADD CONSTRAINT ingestion_events_source_known CHECK (source IN ('BANAMEX_APP', 'BANORTE_APP')),
    DROP CONSTRAINT ingestion_events_reason_known,
    ADD CONSTRAINT ingestion_events_reason_known
        CHECK (reason IN ('NOT_READ', 'UNKNOWN_TEXT', 'UNKNOWN_CARD', 'SEVERAL_CARDS', 'ACCOUNT_ARCHIVED',
                          'DATE_OUT_OF_RANGE', 'POSSIBLE_WITHDRAWAL', 'INVALID_DATA', 'DAILY_LIMIT_REACHED',
                          'MISSING_TIME', 'PURCHASE_NOT_FOUND', 'SEVERAL_PURCHASES', 'PURCHASE_WITH_REFUNDS'));

-- As ingestion_events_same_purchase_idx, for what never has an authorization: the second tells them apart. A
-- purchase of Banamex is not here, because it loses its authorization after 30 days. A merchant that is not
-- allowed is stored as null, and two of them in the same second are the same.
CREATE UNIQUE INDEX ingestion_events_same_moment_idx
    ON ingestion_events (user_id, source, type, ending, merchant, amount, operated_at) NULLS NOT DISTINCT
    WHERE operated_at IS NOT NULL AND (source = 'BANORTE_APP' OR type = 'CANCELLATION');
