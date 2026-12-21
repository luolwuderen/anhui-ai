-- ============================================================
-- V33 系统管理补全：角色/菜单/字典/参数按钮权限、用户授权菜单收敛、
--      系统管理页面所需字典分类与字典项
-- 说明：脚本可重复执行（菜单与授权使用 INSERT IGNORE，字典项按业务键判重）
-- ============================================================

-- 1. 系统管理按钮权限点
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5211, 52, '新建角色', 'B', NULL, NULL, 'system:role:create', NULL, 1, 0, 1),
(5212, 52, '修改角色', 'B', NULL, NULL, 'system:role:update', NULL, 2, 0, 1),
(5213, 52, '删除角色', 'B', NULL, NULL, 'system:role:delete', NULL, 3, 0, 1),
(5214, 52, '配置角色菜单', 'B', NULL, NULL, 'system:role:menu', NULL, 4, 0, 1),
(5311, 53, '新建菜单', 'B', NULL, NULL, 'system:menu:create', NULL, 1, 0, 1),
(5312, 53, '修改菜单', 'B', NULL, NULL, 'system:menu:update', NULL, 2, 0, 1),
(5313, 53, '删除菜单', 'B', NULL, NULL, 'system:menu:delete', NULL, 3, 0, 1),
(5611, 56, '新建字典', 'B', NULL, NULL, 'system:dict:create', NULL, 1, 0, 1),
(5612, 56, '修改字典', 'B', NULL, NULL, 'system:dict:update', NULL, 2, 0, 1),
(5613, 56, '删除字典', 'B', NULL, NULL, 'system:dict:delete', NULL, 3, 0, 1),
(5711, 57, '修改参数', 'B', NULL, NULL, 'system:param:update', NULL, 1, 0, 1),
(5712, 57, '恢复默认参数', 'B', NULL, NULL, 'system:param:reset', NULL, 2, 0, 1);

-- 2. 按钮权限授予：角色管理归安全管理员，字典与参数归系统管理员
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(2, 5211), (2, 5212), (2, 5213), (2, 5214),
(2, 5311), (2, 5312), (2, 5313),
(1, 5611), (1, 5612), (1, 5613),
(1, 5711), (1, 5712);

-- 3. 用户授权已合并至用户管理页，隐藏并停用独立菜单，回收既有授权
UPDATE sys_menu SET visible = 0, status = 0 WHERE id = 54;
DELETE FROM sys_role_menu WHERE menu_id = 54;

-- 4. 系统管理页面字典分类
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('data_scope', '数据范围', 1),
('menu_type', '菜单类型', 1),
('param_type', '参数类型', 1),
('param_category', '参数分类', 1),
('role_status', '角色状态', 1),
('dict_status', '字典状态', 1),
('audit_result', '操作结果', 1),
('login_type', '登录方式', 1),
('login_success', '登录结果', 1);

-- 5. 字典项（按 type_code + code 判重，保证可重复执行）
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'data_scope', 'ALL', '全部数据', 1, 1, 'blue'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'data_scope' AND code = 'ALL');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'data_scope', 'DEPT_AND_CHILD', '本部门及下级', 2, 1, 'green'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'data_scope' AND code = 'DEPT_AND_CHILD');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'data_scope', 'DEPT', '本部门', 3, 1, 'amber'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'data_scope' AND code = 'DEPT');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'data_scope', 'SELF', '仅本人', 4, 1, 'gray'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'data_scope' AND code = 'SELF');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'menu_type', 'M', '模块', 1, 1, 'blue'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'menu_type' AND code = 'M');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'menu_type', 'C', '菜单', 2, 1, 'green'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'menu_type' AND code = 'C');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'menu_type', 'B', '按钮', 3, 1, 'gray'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'menu_type' AND code = 'B');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'param_type', 'NUMBER', '整数', 1, 1, NULL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'param_type' AND code = 'NUMBER');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'param_type', 'DECIMAL', '小数', 2, 1, NULL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'param_type' AND code = 'DECIMAL');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'param_type', 'TEXT', '文本', 3, 1, NULL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'param_type' AND code = 'TEXT');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'param_type', 'SWITCH', '开关', 4, 1, NULL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'param_type' AND code = 'SWITCH');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'param_category', 'BUSINESS', '业务参数', 1, 1, 'blue'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'param_category' AND code = 'BUSINESS');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'param_category', 'API', '接口参数', 2, 1, 'green'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'param_category' AND code = 'API');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'param_category', 'SYSTEM', '系统参数', 3, 1, 'amber'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'param_category' AND code = 'SYSTEM');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'role_status', '1', '启用', 1, 1, 'green'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'role_status' AND code = '1');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'role_status', '0', '停用', 2, 1, 'gray'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'role_status' AND code = '0');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'dict_status', '1', '启用', 1, 1, 'green'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'dict_status' AND code = '1');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'dict_status', '0', '停用', 2, 1, 'gray'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'dict_status' AND code = '0');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'audit_result', 'SUCCESS', '成功', 1, 1, 'green'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'audit_result' AND code = 'SUCCESS');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'audit_result', 'FAIL', '失败', 2, 1, 'red'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'audit_result' AND code = 'FAIL');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'login_type', 'LOCAL', '本地认证', 1, 1, 'blue'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'login_type' AND code = 'LOCAL');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'login_type', 'SSO', '统一身份认证', 2, 1, 'green'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'login_type' AND code = 'SSO');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'login_success', '1', '成功', 1, 1, 'green'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'login_success' AND code = '1');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'login_success', '0', '失败', 2, 1, 'red'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'login_success' AND code = '0');
