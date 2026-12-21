-- ============================================================
-- V39 菜单变更历史按钮权限
-- 说明：脚本可重复执行
-- ============================================================

INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5320, 53, '菜单变更历史', 'B', NULL, NULL, 'system:menu:history', NULL, 10, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(2, 5320);
