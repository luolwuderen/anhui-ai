-- ============================================================
-- M7 AI 助手问答：知识库检索增强问答（接口 /api/ai/assistant/ask）
-- 权限复用知识库查看权限 kb:list，避免新增独立权限点
-- ============================================================
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(92, 90, 'AI 助手问答', 'C', '/ai/assistant', 'ai/assistant', 'kb:list', NULL, 2, 1, 1);

-- 角色授权：系统管理员、安全管理员、业务审核员可提问（与知识库查看权限保持一致）
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 92), (2, 92), (4, 92);
