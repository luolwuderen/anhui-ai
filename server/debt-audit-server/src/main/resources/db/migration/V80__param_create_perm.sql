-- ============================================================
-- V80 参数配置新增参数权限点
-- 背景：原型「参数配置」提供新增参数能力，接口需独立权限点并纳入授权。
-- 幂等：INSERT IGNORE，可重复执行。
-- ============================================================

INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5713, 57, '新增参数', 'B', NULL, NULL, 'system:param:create', NULL, 3, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 5713);
