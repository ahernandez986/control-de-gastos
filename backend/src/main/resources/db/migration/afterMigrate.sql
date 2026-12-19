-- Flyway runs this on every start, before Spring Modulith resumes pending events.
-- Modulith 2.2 skips events already in RESUBMITTED, so one interrupted there would never finish.
UPDATE event_publication SET status = 'FAILED' WHERE status = 'RESUBMITTED';
