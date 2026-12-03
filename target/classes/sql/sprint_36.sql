ALTER TABLE `tenant`
    ADD COLUMN `smtp_host` varchar(255) DEFAULT NULL,
    ADD COLUMN `smtp_port` int DEFAULT NULL,
    ADD COLUMN `smtp_username` varchar(255) DEFAULT NULL,
    ADD COLUMN `smtp_security` varchar(20) DEFAULT NULL,
    ADD COLUMN `smtp_password_encrypted` varchar(1500) DEFAULT NULL;
