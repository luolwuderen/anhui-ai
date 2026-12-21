-- ============================================================
-- V9 数据对接骨架
-- 1. 同步水位（增量抽取状态）
-- 2. 同步日志（抽取 / 回传）
-- 3. 回传幂等记录（同一轮次项目仅回传一次）
-- 4. 数据对接菜单与按钮权限
-- 全部采用可重复执行写法
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_sync_cursor (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    biz_type     VARCHAR(30) NOT NULL COMMENT '业务类型 PROJECT_REVIEW/REVIEW_RESULT',
    cursor_value VARCHAR(64)          DEFAULT NULL COMMENT '同步水位',
    remark       VARCHAR(200)         DEFAULT NULL,
    update_time  DATETIME             DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sync_cursor (biz_type)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '数据对接同步水位';

CREATE TABLE IF NOT EXISTS biz_sync_log (
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    direction     VARCHAR(20) NOT NULL COMMENT '方向 INBOUND/OUTBOUND',
    biz_type      VARCHAR(30) NOT NULL COMMENT '业务类型 PROJECT_REVIEW/REVIEW_RESULT',
    trigger_type  VARCHAR(20) NOT NULL COMMENT '触发方式 AUTO/MANUAL/RETRY',
    batch_no      VARCHAR(40) NOT NULL COMMENT '批次号（幂等键）',
    status        VARCHAR(20) NOT NULL COMMENT 'SUCCESS/PARTIAL/FAILED',
    total_count   INT         NOT NULL DEFAULT 0,
    success_count INT         NOT NULL DEFAULT 0,
    fail_count    INT         NOT NULL DEFAULT 0,
    message       VARCHAR(500)         DEFAULT NULL,
    start_time    DATETIME             DEFAULT NULL,
    end_time      DATETIME             DEFAULT NULL,
    create_by     BIGINT               DEFAULT NULL,
    create_time   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sync_batch (batch_no),
    KEY idx_sync_direction (direction),
    KEY idx_sync_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '数据对接同步日志';

CREATE TABLE IF NOT EXISTS biz_sync_result (
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    run_project_id BIGINT      NOT NULL COMMENT '轮次项目ID（幂等键）',
    project_id     BIGINT      NOT NULL COMMENT '项目ID',
    review_result  VARCHAR(20)          DEFAULT NULL COMMENT '回传结论 PASS/FAIL',
    push_time      DATETIME             DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sync_result (run_project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '评审结果回传记录';

-- ============================================================
-- 菜单与权限
-- ============================================================
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(16, 0, '数据对接', 'M', '/sync', NULL, NULL, 'Connection', 25, 1, 1),
(17, 16, '同步日志', 'C', '/sync/log', 'sync/log', 'sync:list', NULL, 1, 1, 1),
(1701, 17, '立即抽取', 'B', NULL, NULL, 'sync:pull', NULL, 1, 0, 1),
(1702, 17, '立即回传', 'B', NULL, NULL, 'sync:push', NULL, 2, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 16), (1, 17), (1, 1701), (1, 1702),
(4, 16), (4, 17), (4, 1701), (4, 1702);

-- ============================================================
-- 演示数据：同步水位与历史同步日志
-- ============================================================
INSERT INTO biz_sync_cursor (biz_type, cursor_value, remark, update_time)
SELECT 'PROJECT_REVIEW', '2026-11-12 16:30:00', '上次抽取待评审项目的水位', '2026-11-12 16:30:00' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_sync_cursor WHERE biz_type = 'PROJECT_REVIEW');

INSERT INTO biz_sync_cursor (biz_type, cursor_value, remark, update_time)
SELECT 'REVIEW_RESULT', '2026-11-12 15:00:00', '上次回传评审结果的水位', '2026-11-12 15:00:00' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_sync_cursor WHERE biz_type = 'REVIEW_RESULT');

INSERT INTO biz_sync_log (direction, biz_type, trigger_type, batch_no, status, total_count, success_count, fail_count, message, start_time, end_time, create_by, create_time)
SELECT 'INBOUND', 'PROJECT_REVIEW', 'AUTO', 'IN-20261112-160000', 'SUCCESS', 3, 3, 0,
       '从一体化债务模块抽取待评审项目 3 个', '2026-11-12 16:00:00', '2026-11-12 16:00:08', 1, '2026-11-12 16:00:08' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_sync_log WHERE batch_no = 'IN-20261112-160000');

INSERT INTO biz_sync_log (direction, biz_type, trigger_type, batch_no, status, total_count, success_count, fail_count, message, start_time, end_time, create_by, create_time)
SELECT 'OUTBOUND', 'REVIEW_RESULT', 'AUTO', 'OUT-20261112-150000', 'SUCCESS', 2, 2, 0,
       '评审结果回传一体化债务模块 2 个项目', '2026-11-12 15:00:00', '2026-11-12 15:00:06', 1, '2026-11-12 15:00:06' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_sync_log WHERE batch_no = 'OUT-20261112-150000');

INSERT INTO biz_sync_log (direction, biz_type, trigger_type, batch_no, status, total_count, success_count, fail_count, message, start_time, end_time, create_by, create_time)
SELECT 'OUTBOUND', 'REVIEW_RESULT', 'RETRY', 'OUT-20261111-174500', 'PARTIAL', 3, 2, 1,
       '1 个项目回传失败：上游接口超时，已转入重试', '2026-11-11 17:45:00', '2026-11-11 17:45:12', 1, '2026-11-11 17:45:12' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_sync_log WHERE batch_no = 'OUT-20261111-174500');

INSERT INTO biz_sync_log (direction, biz_type, trigger_type, batch_no, status, total_count, success_count, fail_count, message, start_time, end_time, create_by, create_time)
SELECT 'INBOUND', 'PROJECT_REVIEW', 'MANUAL', 'IN-20261111-093000', 'FAILED', 0, 0, 0,
       '上游接口连接失败：Connection refused', '2026-11-11 09:30:00', '2026-11-11 09:30:03', 1, '2026-11-11 09:30:03' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_sync_log WHERE batch_no = 'IN-20261111-093000');
