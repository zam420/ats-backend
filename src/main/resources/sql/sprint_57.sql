-- Apply after sprint_56.sql and before deploying automated email settings.
ALTER TABLE job_position ADD COLUMN application_acknowledgement_template VARCHAR(12) NULL;
ALTER TABLE job_position ADD COLUMN rejection_template VARCHAR(12) NULL;
ALTER TABLE job_position ADD COLUMN future_hire_rejection_template VARCHAR(12) NULL;
ALTER TABLE job_position ADD COLUMN online_evaluation_invite_template VARCHAR(12) NULL;
ALTER TABLE job_position ADD COLUMN onsite_evaluation_invite_template VARCHAR(12) NULL;
