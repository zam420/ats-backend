ALTER TABLE `tenant`
    ADD COLUMN `customize_sidebar` tinyint(1) NOT NULL DEFAULT 0;

UPDATE `tenant`
SET `customize_sidebar` = 1
WHERE `subscription_tier` <> 'CORE'
  AND `favicon_path` IS NOT NULL
  AND `menubar_logo_path` IS NOT NULL;
