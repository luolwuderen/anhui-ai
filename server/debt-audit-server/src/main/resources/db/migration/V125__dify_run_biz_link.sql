-- ============================================================
-- V124：Dify 运行记录关联任务执行明细
-- 口径：
--   biz_type/biz_id 记录本次 Dify 运行的业务来源（如 TASK_RUN_PROJECT + biz_task_run_project.id）；
--   手工试运行两列保持 NULL。索引用于任务执行回写、幂等补偿与按业务对象查询。
-- DDL/索引均可重复执行。
-- ============================================================

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_workflow_dify_run ADD COLUMN biz_type VARCHAR(32) DEFAULT NULL COMMENT ''业务关联类型（如 TASK_RUN_PROJECT）'' AFTER workflow_id',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow_dify_run' AND COLUMN_NAME = 'biz_type');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_workflow_dify_run ADD COLUMN biz_id BIGINT DEFAULT NULL COMMENT ''业务关联 ID（如任务执行项目明细 ID）'' AFTER biz_type',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow_dify_run' AND COLUMN_NAME = 'biz_id');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx := (SELECT IF(COUNT(*) = 0,
    'CREATE INDEX idx_dify_run_biz ON biz_workflow_dify_run (biz_type, biz_id)',
    'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow_dify_run'
      AND INDEX_NAME = 'idx_dify_run_biz');
PREPARE stmt FROM @idx; EXECUTE stmt; DEALLOCATE PREPARE stmt;
