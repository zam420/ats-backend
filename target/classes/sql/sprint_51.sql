-- Apply before deploying the dashboard. Existing onboarding dates must be backfilled separately.
-- The dashboard also requires job_position.closed_at for the existing JobPosition.closedAt field.
-- If it does not already exist, add it separately:
-- ALTER TABLE job_position ADD COLUMN closed_at DATETIME(6) NULL;
ALTER TABLE job_application ADD COLUMN on_boarded_date_time DATETIME(6) NULL;
