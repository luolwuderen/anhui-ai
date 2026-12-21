-- ============================================================
-- V82 一体化对接运行支撑
-- 1) 同步日志补充请求追踪号、错误码、耗时，便于定位现场问题
-- 2) 回传记录补充回执号、状态、重试次数
-- 3) 新增回传失败明细表 biz_sync_result_error（按项目留痕、支持重推）
-- 4) 新增单实例调度锁 biz_sync_lock（多副本部署时避免重复抽取）
-- 5) 定时抽取开关取值统一为 true/false，与参数页开关校验一致
-- 说明：ADD COLUMN 用 information_schema 判断后动态执行，脚本可重复执行
-- ============================================================

-- 1. 同步日志补充字段
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_sync_log ADD COLUMN request_id VARCHAR(64) NULL COMMENT ''上游请求追踪号''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sync_log' AND COLUMN_NAME = 'request_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_sync_log ADD COLUMN error_code VARCHAR(64) NULL COMMENT ''失败错误码''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sync_log' AND COLUMN_NAME = 'error_code');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_sync_log ADD COLUMN duration_ms BIGINT NULL COMMENT ''耗时（毫秒）''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sync_log' AND COLUMN_NAME = 'duration_ms');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. 回传记录补充回执与重试字段
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_sync_result ADD COLUMN receipt_no VARCHAR(64) NULL COMMENT ''上游回执号''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sync_result' AND COLUMN_NAME = 'receipt_no');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_sync_result ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT ''SUCCESS'' COMMENT ''回传状态''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sync_result' AND COLUMN_NAME = 'status');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_sync_result ADD COLUMN retry_count INT NOT NULL DEFAULT 0 COMMENT ''重推次数''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sync_result' AND COLUMN_NAME = 'retry_count');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3. 回传失败明细（同一批次同一项目仅留一条，成功后由 biz_sync_result 判定已回传）
CREATE TABLE IF NOT EXISTS biz_sync_result_error (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    batch_no      VARCHAR(40)  NOT NULL COMMENT '回传批次号',
    run_project_id BIGINT      NOT NULL COMMENT '轮次项目ID',
    error_code    VARCHAR(64)           DEFAULT NULL COMMENT '上游或本地错误码',
    error_message VARCHAR(500)          DEFAULT NULL COMMENT '失败原因',
    retry_count   INT          NOT NULL DEFAULT 0 COMMENT '已重推次数',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    tenant_id     BIGINT       NOT NULL DEFAULT 1 COMMENT '所属租户',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sync_error (batch_no, run_project_id),
    KEY idx_sync_error_run (run_project_id),
    KEY idx_sync_error_tenant (tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '评审结果回传失败明细';

-- 4. 单实例调度锁：locked_at 为上次持锁时间，超过租期视为可抢占
CREATE TABLE IF NOT EXISTS biz_sync_lock (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    biz_type   VARCHAR(30) NOT NULL COMMENT '业务类型 PROJECT_REVIEW',
    locked_at  DATETIME             DEFAULT NULL COMMENT '最近持锁时间',
    locked_by  VARCHAR(64)          DEFAULT NULL COMMENT '持锁实例标识',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sync_lock (biz_type)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '数据对接调度锁';

-- 5. 开关取值统一为 true/false（历史值为 0/1）
UPDATE sys_param
SET param_value = CASE param_value WHEN '1' THEN 'true' ELSE 'false' END,
    default_value = 'false',
    remark = 'true 启用，false 关闭；关闭后仅保留手动抽取'
WHERE param_key = 'sync.pull.enabled' AND param_value IN ('0', '1');
