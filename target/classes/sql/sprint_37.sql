-- Grant tenant administrators access to their own Brand Setup.
INSERT INTO `rbac_permission` (`public_id`, `code`, `name`)
SELECT 'i3TtXRG8_Z5n', 'clncure', 'Edit Current Current'
WHERE NOT EXISTS (SELECT 1 FROM `rbac_permission` WHERE `code` = 'clncure');

INSERT INTO `rbac_role_permission` (`role_id`, `permission_code`, `permission_id`)
SELECT r.id, 'clncure', p.id FROM `rbac_role` r
JOIN `rbac_permission` p ON p.code = 'clncure'
WHERE r.id = 101
AND NOT EXISTS (SELECT 1 FROM `rbac_role_permission` rp
                WHERE rp.role_id = r.id AND rp.permission_code = 'clncure');
