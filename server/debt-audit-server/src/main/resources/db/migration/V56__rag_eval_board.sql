-- ============================================================
-- V56 三期评测看板（T11-02）
-- 仅新增菜单与角色授权：RAG 指标趋势与批次对比为只读看板，
-- 复用 T11-01 的 biz_rag_eval_batch / biz_rag_eval_detail 数据与 ai:rag:view 权限。
-- 说明：脚本可重复执行，不预置任何评测数据
-- ============================================================

INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(94, 90, '评测看板', 'C', '/ai/eval-board', 'ai/evalBoard', 'ai:rag:view', NULL, 4, 1, 1);

-- 角色授权：与 RAG 评测一致，三类管理员可查看
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 94),
(2, 94),
(3, 94);
