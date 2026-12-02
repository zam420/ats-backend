-- Preserve existing job-posting logos while adding separate header and banner images.
ALTER TABLE `tenant`
    CHANGE COLUMN `logo_path` `job_posting_logo_path` varchar(255) DEFAULT NULL,
    ADD COLUMN `header_logo_path` varchar(255) DEFAULT NULL,
    ADD COLUMN `banner_path` varchar(255) DEFAULT NULL;
