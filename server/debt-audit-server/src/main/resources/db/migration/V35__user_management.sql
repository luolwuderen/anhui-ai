-- ============================================================
-- V35 用户管理补全：新增“修改用户资料”“删除账号”按钮权限并授予系统管理员
-- 说明：脚本可重复执行
-- ============================================================

INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5106, 51, '修改用户资料', 'B', NULL, NULL, 'system:user:update', NULL, 6, 0, 1),
(5107, 51, '删除账号', 'B', NULL, NULL, 'system:user:delete', NULL, 7, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (1, 5106), (1, 5107);

-- 用户状态字典：页面状态筛选与标签统一取字典值
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES ('user_status', '用户状态', 1);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'user_status', '1', '启用', 1, 1, 'green'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'user_status' AND code = '1');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'user_status', '0', '停用', 2, 1, 'gray'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'user_status' AND code = '0');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'user_status', '2', '冻结', 3, 1, 'red'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'user_status' AND code = '2');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'user_status', '9', '待授权', 4, 1, 'amber'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'user_status' AND code = '9');
