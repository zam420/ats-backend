ALTER TABLE `tenant`
    ADD COLUMN `subscription_tier` varchar(10) NOT NULL DEFAULT 'CORE',
    ADD COLUMN `favicon_path` varchar(255) DEFAULT NULL,
    ADD COLUMN `login_sidebar_path` varchar(255) DEFAULT NULL;
