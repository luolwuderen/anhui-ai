-- ============================================================
-- V38 菜单复制与权限点扫描按钮权限
-- 说明：脚本可重复执行
-- ============================================================

INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5318, 53, '复制菜单', 'B', NULL, NULL, 'system:menu:copy', NULL, 8, 0, 1),
(5319, 53, '权限点扫描', 'B', NULL, NULL, 'system:menu:audit', NULL, 9, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(2, 5318), (2, 5319);
