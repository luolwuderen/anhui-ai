-- ============================================================
-- V123：事件触发记录保存本次新增项目范围，并标记执行轮次范围
--
-- 背景：PROJECT_NEW 事件动态归集项目后，延迟触发在真正派发时无法还原
--       “本次事件新增了哪些项目”，导致执行入口只能重跑整份任务清单。
--       trigger.project_ids 以 JSON 数组文本保存增量项目 ID；为空表示历史
--       触发、批次/材料事件或全量触发。run.exec_scope 区分 FULL/INCREMENTAL，
--       供列表增量口径找到最近一次全量基线。
-- 可重复执行：DDL 先查 information_schema。
-- ============================================================

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_task_trigger ADD COLUMN project_ids TEXT NULL COMMENT ''本次事件新增项目ID JSON 数组；空表示全量触发'' AFTER event_batch',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task_trigger' AND COLUMN_NAME = 'project_ids');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_task_run ADD COLUMN exec_scope VARCHAR(16) NOT NULL DEFAULT ''FULL'' COMMENT ''执行范围 FULL/INCREMENTAL'' AFTER engine',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task_run' AND COLUMN_NAME = 'exec_scope');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
