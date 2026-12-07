-- Apply before deploying. Backfill job_function with a JobFunction enum name and
-- department with the matching department public_id for each existing job.
-- Office data is retained, but is no longer used by the application.
ALTER TABLE job_position MODIFY COLUMN office VARCHAR(100) NULL;
ALTER TABLE job_position ADD COLUMN job_function VARCHAR(40) NULL;
