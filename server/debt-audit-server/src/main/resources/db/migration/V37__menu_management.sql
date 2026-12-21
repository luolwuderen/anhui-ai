-- ============================================================
-- V37 菜单管理补全：排序、批量启停、导入、导出按钮权限
-- 说明：脚本可重复执行
-- ============================================================

INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5314, 53, '调整菜单排序', 'B', NULL, NULL, 'system:menu:sort', NULL, 4, 0, 1),
(5315, 53, '批量变更菜单状态', 'B', NULL, NULL, 'system:menu:batch', NULL, 5, 0, 1),
(5316, 53, '导入菜单配置', 'B', NULL, NULL, 'system:menu:import', NULL, 6, 0, 1),
(5317, 53, '导出菜单配置', 'B', NULL, NULL, 'system:menu:export', NULL, 7, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(2, 5314), (2, 5315), (2, 5316), (2, 5317);

-- 可见性 / 菜单状态字典：列表标签与表单下拉统一取字典值
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES ('menu_visible', '菜单可见性', 1);
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES ('menu_status', '菜单状态', 1);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'menu_visible', '1', '显示', 1, 1, 'green'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'menu_visible' AND code = '1');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'menu_visible', '0', '隐藏', 2, 1, 'gray'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'menu_visible' AND code = '0');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'menu_status', '1', '启用', 1, 1, 'green'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'menu_status' AND code = '1');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'menu_status', '0', '停用', 2, 1, 'gray'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'menu_status' AND code = '0');
