-- Install My Interviews access for the same built-in roles as the production seed.
INSERT INTO `rbac_permission` (`public_id`, `code`, `name`)
SELECT 'MyItvXR8_Z6o', 'itvs', 'interview search'
WHERE NOT EXISTS (SELECT 1 FROM `rbac_permission` WHERE `code` = 'itvs');

INSERT INTO `rbac_role_permission` (`role_id`, `permission_code`, `permission_id`)
SELECT r.id, 'itvs', p.id FROM `rbac_role` r
JOIN `rbac_permission` p ON p.code = 'itvs'
WHERE r.id IN (1, 101, 102, 103, 104)
AND NOT EXISTS (SELECT 1 FROM `rbac_role_permission` rp
                WHERE rp.role_id = r.id AND rp.permission_code = 'itvs');
