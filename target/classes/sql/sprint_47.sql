ALTER TABLE `tenant`
    ADD COLUMN `email_header_banner_path` varchar(255) DEFAULT NULL,
    ADD COLUMN `email_header_banner_enabled` tinyint(1) NOT NULL DEFAULT 0,
    ADD COLUMN `email_footer_banner_path` varchar(255) DEFAULT NULL,
    ADD COLUMN `email_footer_banner_enabled` tinyint(1) NOT NULL DEFAULT 0;

UPDATE `tenant`
SET `email_header_banner_path` = CASE WHEN `email_banner_placement` = 'HEADER' THEN `email_banner_path` ELSE NULL END,
    `email_header_banner_enabled` = CASE WHEN `email_banner_placement` = 'HEADER' THEN `email_banner_enabled` ELSE 0 END,
    `email_footer_banner_path` = CASE WHEN `email_banner_placement` = 'FOOTER' THEN `email_banner_path` ELSE NULL END,
    `email_footer_banner_enabled` = CASE WHEN `email_banner_placement` = 'FOOTER' THEN `email_banner_enabled` ELSE 0 END;

-- Retain the legacy columns as a migration snapshot; the application no longer updates them.
