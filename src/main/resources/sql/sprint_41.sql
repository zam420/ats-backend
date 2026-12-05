-- Before running, inspect legacy records with any SMTP field set and repair incomplete
-- records, invalid ports or unsupported security values. MySQL DDL is not transactional:
-- if the INSERT fails, the empty table remains and must be removed before retrying.
-- Legacy columns are intentionally retained for recovery and can be removed separately
-- after verifying the migrated data.
CREATE TABLE `tenant_smtp_account` (
    `id` varchar(36) NOT NULL,
    `tenant_id` bigint NOT NULL,
    `host` varchar(255) NOT NULL,
    `port` int NOT NULL,
    `username` varchar(255) NOT NULL,
    `security` varchar(20) NOT NULL,
    `password_encrypted` varchar(1500) NOT NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `uk_tenant_smtp_username` UNIQUE (`tenant_id`, `username`),
    CONSTRAINT `fk_tenant_smtp_tenant` FOREIGN KEY (`tenant_id`) REFERENCES `tenant` (`id`)
);

-- Check incomplete or unsupported legacy settings before running this migration.
-- An invalid row makes the insert fail; the legacy columns are retained for recovery.
INSERT INTO `tenant_smtp_account` (`id`, `tenant_id`, `host`, `port`, `username`, `security`, `password_encrypted`)
SELECT UUID(), `id`, NULLIF(TRIM(`smtp_host`), ''), CASE WHEN `smtp_port` BETWEEN 1 AND 65535 THEN `smtp_port` ELSE NULL END,
       NULLIF(TRIM(`smtp_username`), ''),
       CASE WHEN UPPER(TRIM(`smtp_security`)) IN ('STARTTLS', 'TLS', 'NONE') THEN UPPER(TRIM(`smtp_security`)) ELSE NULL END,
       NULLIF(`smtp_password_encrypted`, '')
FROM `tenant`
WHERE `smtp_host` IS NOT NULL OR `smtp_port` IS NOT NULL OR `smtp_username` IS NOT NULL
   OR `smtp_security` IS NOT NULL OR `smtp_password_encrypted` IS NOT NULL;
