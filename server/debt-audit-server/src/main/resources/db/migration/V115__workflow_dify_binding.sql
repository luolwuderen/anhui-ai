-- ============================================================
-- V115：本地工作流与独立 Dify 应用的一对一映射
-- 口径：
--   engine_type=LOCAL（默认）继续使用本地 DAG/步骤引擎；
--   engine_type=DIFY 使用 dify_app_id 对应的 Dify Workflow App 设计与执行，
--   dify_api_key_cipher 以 SM4 加密存储该应用的 Service API Key。
-- 说明：DDL 与唯一索引均可重复执行；不迁移历史流程定义。
-- ============================================================

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_workflow ADD COLUMN engine_type VARCHAR(16) NOT NULL DEFAULT ''LOCAL'' COMMENT ''执行引擎：LOCAL/DIFY'' AFTER pipeline_mode',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow' AND COLUMN_NAME = 'engine_type');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_workflow ADD COLUMN dify_app_id VARCHAR(64) DEFAULT NULL COMMENT ''绑定的 Dify 应用 ID'' AFTER engine_type',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow' AND COLUMN_NAME = 'dify_app_id');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_workflow ADD COLUMN dify_api_key_cipher VARCHAR(512) DEFAULT NULL COMMENT ''加密存储的 Dify 应用 Service API Key'' AFTER dify_app_id',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow' AND COLUMN_NAME = 'dify_api_key_cipher');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_workflow ADD COLUMN dify_bound_time DATETIME DEFAULT NULL COMMENT ''Dify 应用绑定时间'' AFTER dify_api_key_cipher',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow' AND COLUMN_NAME = 'dify_bound_time');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 唯一索引允许 MySQL InnoDB 中存在多个 NULL；V115 新增字段尚无业务值，不存在重复。
SET @idx := (SELECT IF(COUNT(*) = 0,
    'CREATE UNIQUE INDEX uk_workflow_dify_app ON biz_workflow (dify_app_id)',
    'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow'
      AND INDEX_NAME = 'uk_workflow_dify_app');
PREPARE stmt FROM @idx; EXECUTE stmt; DEALLOCATE PREPARE stmt;
