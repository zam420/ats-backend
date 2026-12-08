-- Apply after sprint_55.sql and before deploying the job configuration fields.
ALTER TABLE job_position ADD COLUMN min_salary VARCHAR(50) NULL;
ALTER TABLE job_position ADD COLUMN max_salary VARCHAR(50) NULL;
ALTER TABLE job_position ADD COLUMN salary_currency VARCHAR(3) NULL;
ALTER TABLE job_position ADD COLUMN expat_sponsorship VARCHAR(50) NOT NULL DEFAULT 'NOT_SUPPORTED';
