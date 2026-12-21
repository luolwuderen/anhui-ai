-- ============================================================
-- V40 用户管理补全：在线会话按钮权限与在线状态字典
-- 说明：脚本可重复执行
-- ============================================================

INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5108, 51, '查看在线会话', 'B', NULL, NULL, 'system:session:list', NULL, 8, 0, 1),
(5109, 51, '强制下线', 'B', NULL, NULL, 'system:session:kick', NULL, 9, 0, 1);

-- 会话管理归属用户管理，授予系统管理员
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (1, 5108), (1, 5109);

-- 在线会话状态字典：会话列表标签统一取字典值
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES ('session_status', '会话状态', 1);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'session_status', '1', '在线', 1, 1, 'green'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'session_status' AND code = '1');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'session_status', '0', '已下线', 2, 1, 'gray'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'session_status' AND code = '0');
