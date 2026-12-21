-- ============================================================
-- V44 审计工作台：独立菜单页（需求 3.8（4）深化）
-- 说明：仅授予审计管理员，复用 system:audit:list 权限点；脚本可重复执行
-- ============================================================

INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5810, 50, '审计工作台', 'C', '/system/audit/workbench', 'system/auditworkbench', 'system:audit:list', NULL, 0, 1, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (3, 5810);
