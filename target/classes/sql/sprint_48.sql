ALTER TABLE `tenant`
    ADD COLUMN `job_board_enabled` tinyint(1) NOT NULL DEFAULT 0;

UPDATE `tenant`
SET `job_board_enabled` = 1
WHERE `job_board_path` IS NOT NULL;
