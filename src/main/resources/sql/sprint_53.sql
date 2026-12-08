-- Apply after sprint_51.sql and before deploying the onboarding flag.
ALTER TABLE job_application ADD COLUMN is_onboarded BOOLEAN NOT NULL DEFAULT FALSE;

-- Older applications may already be onboarded without a recorded onboarding date.
UPDATE job_application
SET is_onboarded = TRUE
WHERE on_boarded_date_time IS NOT NULL
   OR EXISTS (
       SELECT 1 FROM job_recruitment_pipeline_round r
       WHERE r.id = job_application.recruitment_pipeline_stage
         AND r.job_position = job_application.job_position_id
         AND r.round_type = 'ONBOARDED'
   );
