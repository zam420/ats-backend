-- Use a string column so the new email template types are accepted by MySQL enum-backed schemas.
ALTER TABLE `email_template` MODIFY COLUMN `email_template_type` varchar(40) DEFAULT NULL;
