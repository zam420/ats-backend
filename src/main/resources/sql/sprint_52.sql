-- Apply before deploying pipeline ordering and evaluation location changes.
ALTER TABLE job_application ADD COLUMN stage_entered_at DATETIME(6) NULL;
ALTER TABLE candidate_evaluation_round
    ADD COLUMN location_type VARCHAR(20) NULL,
    ADD COLUMN location VARCHAR(1000) NULL;
