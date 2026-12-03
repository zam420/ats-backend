-- Guest applications are linked to a verified candidate account when the candidate signs in.
ALTER TABLE `job_application`
    MODIFY COLUMN `candidate_user_id` bigint DEFAULT NULL,
    ADD INDEX `idx_job_application_guest_claim` (`email`, `candidate_user_id`);
