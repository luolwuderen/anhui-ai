-- ============================================================
-- V34 角色管理补全：新增“移除角色成员”按钮权限并授予安全管理员
-- 说明：脚本可重复执行
-- ============================================================

INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5215, 52, '移除角色成员', 'B', NULL, NULL, 'system:role:user:remove', NULL, 5, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (2, 5215);
