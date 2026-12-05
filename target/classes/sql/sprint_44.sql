-- Existing templates must have a type before this migration can make it mandatory.
ALTER TABLE `email_template`
    MODIFY COLUMN `email_template_type` varchar(40) NOT NULL,
    ADD COLUMN `is_default_system_template` tinyint(1) NOT NULL DEFAULT 0,
    ADD COLUMN `active_default_type` varchar(40)
        GENERATED ALWAYS AS (
            CASE WHEN `is_public_for_all` = 1 AND `deactivated` = 0 AND `is_default_system_template` = 1
                 THEN `email_template_type` ELSE NULL END
        ) STORED,
    ADD UNIQUE KEY `uk_email_template_active_default_type` (`active_default_type`);

-- This row serializes default selection, including the first default for a type.
CREATE TABLE `email_template_default_lock` (`id` int NOT NULL PRIMARY KEY);
INSERT INTO `email_template_default_lock` (`id`) VALUES (1);
