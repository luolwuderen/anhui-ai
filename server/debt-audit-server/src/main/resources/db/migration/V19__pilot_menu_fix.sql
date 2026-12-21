-- ============================================================
-- V19 修复试点菜单编号：避开系统管理菜单 50-59 / 5101-5104
-- 背景：V18 早期版本复用 50/51/52、5101-5105、5201-5202，与系统管理菜单冲突，
--       现统一迁移至 70 / 71 / 72 与 7101-7105、7201-7202，并恢复系统管理菜单。
-- ============================================================

-- 恢复系统管理菜单（用户管理 / 角色管理）
UPDATE sys_menu SET parent_id = 50, name = '用户管理', type = 'C', path = '/system/user',
    component = 'system/user', perm = 'system:user:list', icon = NULL, sort = 1, visible = 1, status = 1
WHERE id = 51;
UPDATE sys_menu SET parent_id = 50, name = '角色管理', type = 'C', path = '/system/role',
    component = 'system/role', perm = 'system:role:list', icon = NULL, sort = 2, visible = 1, status = 1
WHERE id = 52;

-- 清理早期误占用的按钮
DELETE FROM sys_role_menu WHERE menu_id IN (5105, 5201, 5202);
DELETE FROM sys_menu WHERE id IN (5105, 5201, 5202);

-- 试点与质量菜单（新编号，可重复执行）
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(70, 0, '试点与质量', 'M', '/pilot-root', NULL, NULL, 'DataAnalysis', 32, 1, 1),
(71, 70, '试点运行', 'C', '/pilot', 'pilot/index', 'pilot:list', NULL, 1, 1, 1),
(72, 70, '质量抽检', 'C', '/pilot/sample', 'pilot/sample', 'sample:list', NULL, 2, 1, 1),
(7101, 71, '查看试点批次', 'B', NULL, NULL, 'pilot:view', NULL, 1, 0, 1),
(7102, 71, '新建试点批次', 'B', NULL, NULL, 'pilot:create', NULL, 2, 0, 1),
(7103, 71, '启动试点批次', 'B', NULL, NULL, 'pilot:start', NULL, 3, 0, 1),
(7104, 71, '导出试点报告', 'B', NULL, NULL, 'pilot:report', NULL, 4, 0, 1),
(7105, 71, '导出配置资产', 'B', NULL, NULL, 'pilot:config', NULL, 5, 0, 1),
(7201, 72, '查看抽检结论', 'B', NULL, NULL, 'sample:view', NULL, 1, 0, 1),
(7202, 72, '新增抽检结论', 'B', NULL, NULL, 'sample:create', NULL, 2, 0, 1);

UPDATE sys_menu SET parent_id = 70 WHERE id IN (71, 72);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 70), (1, 71), (1, 72), (1, 7101), (1, 7102), (1, 7103), (1, 7104), (1, 7105), (1, 7201), (1, 7202),
(4, 70), (4, 71), (4, 72), (4, 7101), (4, 7102), (4, 7103), (4, 7104), (4, 7105), (4, 7201), (4, 7202);
