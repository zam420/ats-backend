-- Existing templates retain a null type until a user selects one.
ALTER TABLE `email_template` ADD COLUMN `email_template_type` varchar(40) DEFAULT NULL;
