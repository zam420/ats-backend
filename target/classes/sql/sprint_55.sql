-- Apply after sprint_54.sql and before deploying AI evaluation tracking.
ALTER TABLE job_application
    ADD COLUMN ai_evaluation VARCHAR(30) NOT NULL DEFAULT 'NONE';
