-- ============================================================
-- V36 角色管理补全：成员添加、批量状态、导入、导出按钮权限
-- 说明：脚本可重复执行
-- ============================================================

INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5216, 52, '添加角色成员', 'B', NULL, NULL, 'system:role:user:add', NULL, 6, 0, 1),
(5217, 52, '批量变更角色状态', 'B', NULL, NULL, 'system:role:batch', NULL, 7, 0, 1),
(5218, 52, '导入角色配置', 'B', NULL, NULL, 'system:role:import', NULL, 8, 0, 1),
(5219, 52, '导出角色配置', 'B', NULL, NULL, 'system:role:export', NULL, 9, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(2, 5216), (2, 5217), (2, 5218), (2, 5219);
