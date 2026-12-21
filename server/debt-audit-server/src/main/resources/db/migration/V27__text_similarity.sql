-- ============================================================
-- V27 文本相似度比对（T05-17）
-- 说明：仅新增按钮权限与授权，可重复执行
-- ============================================================

INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(18108, 181, '文本相似度比对', 'B', NULL, NULL, 'ai:similarity:compare', NULL, 8, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 18108), (4, 18108);
