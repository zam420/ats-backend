ALTER TABLE `email_template`
    ADD COLUMN `is_default_brand_template` tinyint(1) NOT NULL DEFAULT 0,
    ADD COLUMN `active_brand_default_type` varchar(40)
        GENERATED ALWAYS AS (
            CASE WHEN `is_public_for_all` = 0 AND `deactivated` = 0 AND `is_default_brand_template` = 1
                 THEN `email_template_type` ELSE NULL END
        ) STORED,
    ADD UNIQUE KEY `uk_email_template_brand_default` (`tenant_id`, `active_brand_default_type`);
