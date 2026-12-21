-- ============================================================
-- V2 用户管理按钮级权限点（挂在“用户管理”菜单下，不在导航中显示）
-- ============================================================

INSERT INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5101, 51, '新建用户', 'B', NULL, NULL, 'system:user:create', NULL, 1, 0, 1),
(5102, 51, '变更账号状态', 'B', NULL, NULL, 'system:user:status', NULL, 2, 0, 1),
(5103, 51, '重置口令', 'B', NULL, NULL, 'system:user:reset', NULL, 3, 0, 1),
(5104, 51, '用户授权', 'B', NULL, NULL, 'system:user:grant', NULL, 4, 0, 1);

-- 系统管理员具备用户管理全部按钮权限
INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 5101), (1, 5102), (1, 5103), (1, 5104);
