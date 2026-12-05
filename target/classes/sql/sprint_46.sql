ALTER TABLE `tenant`
    ADD COLUMN `email_banner_path` varchar(255) DEFAULT NULL,
    ADD COLUMN `email_banner_enabled` tinyint(1) NOT NULL DEFAULT 0,
    ADD COLUMN `email_banner_placement` varchar(6) NOT NULL DEFAULT 'HEADER';
