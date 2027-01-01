-- The person can discard a pending notification. The row stays until the purge of its 30 days, so that a resend
-- does not bring it back. It has no reason and no transaction, as the other constraints already say.

ALTER TABLE ingestion_events
    DROP CONSTRAINT ingestion_events_status_known,
    ADD CONSTRAINT ingestion_events_status_known CHECK (status IN ('PENDING', 'RECORDED', 'DISCARDED'));
