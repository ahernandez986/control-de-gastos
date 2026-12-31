-- The table of the ingestion module: the notifications that Shortcuts sends. As in V7, the application creates
-- the identifiers and the dates, and there are no foreign keys to other modules (docs/adr/0011).
-- What is pending lives here and not in transactions, so it cannot be in any total.

CREATE TABLE ingestion_events
(
    id                 UUID PRIMARY KEY,
    user_id            UUID NOT NULL,
    source             TEXT NOT NULL,
    status             TEXT NOT NULL,
    -- Why it is pending.
    reason             TEXT,
    -- As the phone sent it. Deleted after 30 days, with the authorization.
    text               TEXT,
    -- What was recognized. A pending one keeps it, so that the person can still complete it.
    ending             TEXT,
    merchant           TEXT,
    amount             NUMERIC(12, 2),
    -- In Mexico City, as the bank wrote it.
    operated_at        TIMESTAMP WITHOUT TIME ZONE,
    bank_authorization TEXT,
    -- The movement that it recorded, which the person may have deleted later.
    transaction_id     UUID,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ingestion_events_source_known CHECK (source IN ('BANAMEX_APP')),
    CONSTRAINT ingestion_events_status_known CHECK (status IN ('PENDING', 'RECORDED')),
    CONSTRAINT ingestion_events_reason_known
        CHECK (reason IN ('NOT_READ', 'UNKNOWN_TEXT', 'UNKNOWN_CARD', 'SEVERAL_CARDS', 'ACCOUNT_ARCHIVED',
                          'DATE_OUT_OF_RANGE', 'POSSIBLE_WITHDRAWAL', 'INVALID_DATA', 'DAILY_LIMIT_REACHED')),
    CONSTRAINT ingestion_events_only_pending_has_reason CHECK ((status = 'PENDING') = (reason IS NOT NULL)),
    CONSTRAINT ingestion_events_recorded_has_transaction CHECK ((status = 'RECORDED') = (transaction_id IS NOT NULL)),
    CONSTRAINT ingestion_events_text_length CHECK (char_length(text) BETWEEN 1 AND 1000),
    CONSTRAINT ingestion_events_ending_format CHECK (ending ~ '^[0-9]{3,4}$')
);

-- The same purchase notified twice. The application looks for it first, with the user locked; this is the
-- last barrier against recording it twice.
CREATE UNIQUE INDEX ingestion_events_same_purchase_idx
    ON ingestion_events (user_id, source, ending, bank_authorization, amount, CAST(operated_at AS DATE))
    WHERE bank_authorization IS NOT NULL;

-- The ones of a user in a day.
CREATE INDEX ingestion_events_user_id_created_at_idx ON ingestion_events (user_id, created_at);

-- What the purge looks for (docs/adr/0009). A pending one without its text is no longer in it.
CREATE INDEX ingestion_events_to_purge_idx ON ingestion_events (created_at)
    WHERE status <> 'PENDING' OR text IS NOT NULL;
