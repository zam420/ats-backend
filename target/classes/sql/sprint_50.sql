-- Apply before deploying the new application. Keep the old value as a snapshot.
ALTER TABLE job_position
    MODIFY COLUMN department VARCHAR(100) NULL,
    ADD COLUMN department_id BIGINT NULL,
    ADD COLUMN department_public_id VARCHAR(12) NULL,
    ADD CONSTRAINT fk_job_position_department FOREIGN KEY (department_id) REFERENCES department(id);

-- Manually backfill both new columns for every existing job using a department
-- belonging to the same tenant. The old department column may contain either
-- a name or a public ID, depending on when the job was saved.
-- Verify that both columns are populated and refer to the same department and
-- tenant before enforcing the required constraints and starting the application:
-- ALTER TABLE job_position MODIFY COLUMN department_id BIGINT NOT NULL,
--     MODIFY COLUMN department_public_id VARCHAR(12) NOT NULL;
