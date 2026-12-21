-- Flyway runs this on every start, before Spring Modulith resumes pending events.
-- Modulith 2.2 skips events already in RESUBMITTED, so one interrupted there would never finish.
UPDATE event_publication SET status = 'FAILED' WHERE status = 'RESUBMITTED';

-- When the application connects with a role other than the one that migrates, that role may read
-- and write data but not change the schema or the migration history. Runs again after every
-- migration, so new tables are covered. Locally and in CI both roles are the same.
DO $$
DECLARE
  app_role text := '${app_role}';
BEGIN
  IF app_role <> current_user AND EXISTS (SELECT FROM pg_roles WHERE rolname = app_role) THEN
    EXECUTE format('GRANT USAGE ON SCHEMA public TO %I', app_role);
    EXECUTE format('GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO %I', app_role);
    EXECUTE format('GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO %I', app_role);
    EXECUTE format('REVOKE ALL ON flyway_schema_history FROM %I', app_role);
  END IF;
END $$;
