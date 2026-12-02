-- Existing tenants may set their job board path when next edited.
ALTER TABLE `tenant`
    ADD COLUMN `job_board_path` varchar(50) DEFAULT NULL,
    ADD CONSTRAINT `uk_tenant_job_board_path` UNIQUE (`job_board_path`);
