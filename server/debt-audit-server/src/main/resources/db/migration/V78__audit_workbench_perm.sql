-- ============================================================
-- V78 审计工作台权限收敛
-- 背景：V75 为系统管理员补齐「操作日志」菜单可见性时使用 system:audit:list，
--       与审计工作台共用同一权限，导致系统管理员可读取审计工作台全部数据，
--       与「审计工作台仅审计管理员可见」的三员分权要求冲突。
-- 处理：审计工作台菜单与接口改用独立权限 system:audit:workbench，仅授予审计管理员；
--       操作日志继续使用 system:audit:list，系统管理员与审计管理员可读。
-- 幂等：UPDATE + INSERT IGNORE，可重复执行。
-- ============================================================

UPDATE sys_menu SET perm = 'system:audit:workbench' WHERE id = 5810;

DELETE FROM sys_role_menu WHERE menu_id = 5810 AND role_id <> 3;

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (3, 5810);
