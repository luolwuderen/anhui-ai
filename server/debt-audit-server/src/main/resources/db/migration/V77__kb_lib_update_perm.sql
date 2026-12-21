-- ============================================================
-- V77 知识库编辑权限
-- 债务知识库维护新增「编辑知识库」按钮权限 kb:update，用于编辑基础信息与启停知识库
-- 可重复执行：INSERT IGNORE 避免固定主键冲突
-- ============================================================

INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status)
VALUES (6105, 61, '编辑知识库', 'B', NULL, NULL, 'kb:update', NULL, 5, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 6105), (4, 6105);
