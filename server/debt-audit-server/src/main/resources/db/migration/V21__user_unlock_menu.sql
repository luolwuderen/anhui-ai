-- M9 补丁：账号人工解锁按钮（解锁须填写原因并留痕）
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status)
VALUES (5105, 51, '解锁账号', 'B', NULL, NULL, 'system:user:unlock', NULL, 5, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (1, 5105), (2, 5105);
