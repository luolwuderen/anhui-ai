-- ============================================================
-- V26 模型用量看板（T09-16）与项目维度用量（T06-18 配额预算）
-- 说明：脚本可重复执行
-- ============================================================

-- 1. 用量表补充项目维度：执行链路透传项目后可按项目核算 token
SET @add_project := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_ai_usage ADD COLUMN project_id BIGINT DEFAULT NULL COMMENT ''关联项目ID，未透传时为空'' AFTER scene',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'biz_ai_usage'
      AND COLUMN_NAME = 'project_id'
);
PREPARE stmt_add_project FROM @add_project;
EXECUTE stmt_add_project;
DEALLOCATE PREPARE stmt_add_project;

SET @add_project_idx := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_ai_usage ADD KEY idx_ai_usage_project_time (project_id, create_time)',
              'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'biz_ai_usage'
      AND INDEX_NAME = 'idx_ai_usage_project_time'
);
PREPARE stmt_add_project_idx FROM @add_project_idx;
EXECUTE stmt_add_project_idx;
DEALLOCATE PREPARE stmt_add_project_idx;

-- 2. 菜单：AI 运营 / 用量看板
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(90, 0, 'AI 运营', 'M', '/ai-root', NULL, NULL, 'DataLine', 96, 1, 1),
(91, 90, '用量看板', 'C', '/ai/usage', 'ai/usage', 'ai:usage:view', NULL, 1, 1, 1),
(9101, 91, '导出用量', 'B', NULL, NULL, 'ai:usage:export', NULL, 1, 0, 1);

-- 3. 角色授权：系统管理员、安全管理员、审计管理员可查看，导出仅前两者
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 90), (1, 91), (1, 9101),
(2, 90), (2, 91), (2, 9101),
(3, 90), (3, 91);
