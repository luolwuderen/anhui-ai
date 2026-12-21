-- ============================================================
-- V85 任务执行项目级结论回写
-- 1) 执行明细补充对应的工作流运行编号，便于按项目追溯编排执行
-- 2) 执行明细补充失败原因，流程无结论或执行失败时如实落库，不伪造结论
-- 说明：ADD COLUMN 用 information_schema 判断后动态执行，脚本可重复执行
-- ============================================================

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_task_run_project ADD COLUMN workflow_run_id BIGINT NULL COMMENT ''该项目对应的流程运行ID''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task_run_project' AND COLUMN_NAME = 'workflow_run_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_task_run_project ADD COLUMN error_message VARCHAR(500) NULL COMMENT ''项目执行失败或无结论原因''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task_run_project' AND COLUMN_NAME = 'error_message');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
