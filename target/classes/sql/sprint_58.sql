-- Apply after sprint_57.sql and before deploying AI candidate screening.
ALTER TABLE job_application ADD COLUMN ai_evaluation_reason TEXT NULL;
