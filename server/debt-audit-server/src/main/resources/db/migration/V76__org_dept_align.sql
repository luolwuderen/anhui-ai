-- ============================================================
-- V76 用户管理按 1209 原型调整：组织机构（机关 → 部门 → 账号）
-- 说明：
--   1) sys_dept 增加 dept_type（ORG 机关 / DEPT 部门），存量根节点标记为机关；
--   2) 新增部门维护按钮权限点（新建 / 修改 / 删除）并授予系统管理员；
-- 幂等：加列用 information_schema 判断，菜单与授权用 INSERT IGNORE。
-- ============================================================

-- 1. 部门类型
SET @ddl := (SELECT IF(COUNT(*) = 0,
                       'ALTER TABLE sys_dept ADD COLUMN dept_type VARCHAR(10) NOT NULL DEFAULT ''DEPT'' COMMENT ''ORG 机关 / DEPT 部门'' AFTER code',
                       'SELECT 1')
             FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE()
               AND TABLE_NAME = 'sys_dept'
               AND COLUMN_NAME = 'dept_type');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 存量根节点为机关，其余保持部门
UPDATE sys_dept SET dept_type = 'ORG' WHERE parent_id = 0;

-- 2. 部门维护权限点
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5111, 51, '新建部门', 'B', NULL, NULL, 'system:dept:create', NULL, 11, 0, 1),
(5112, 51, '修改部门', 'B', NULL, NULL, 'system:dept:update', NULL, 12, 0, 1),
(5113, 51, '删除部门', 'B', NULL, NULL, 'system:dept:delete', NULL, 13, 0, 1);

-- 3. 系统管理员具备部门维护权限
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 5111), (1, 5112), (1, 5113);
