-- ============================================================
-- V79 数据对接同步明细
-- 背景：同步日志按批次记录，页面无法按项目 / 申报批次检索；
--       原型「数据对接」以项目为行展示，需日志与项目一对多。
-- 处理：新增 biz_sync_log_item 保存每次抽取 / 回传涉及的项目明细，
--       原有批次日志保留为汇总头，历史日志回填一条明细以保持可检索。
-- 幂等：CREATE TABLE IF NOT EXISTS + 回填判重，可重复执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_sync_log_item (
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    log_id        BIGINT      NOT NULL COMMENT '同步日志ID',
    project_id    BIGINT               DEFAULT NULL COMMENT '项目ID',
    project_code  VARCHAR(64)          DEFAULT NULL COMMENT '项目编码',
    project_name  VARCHAR(200)         DEFAULT NULL COMMENT '项目名称',
    project_batch VARCHAR(100)         DEFAULT NULL COMMENT '申报批次',
    review_result VARCHAR(20)          DEFAULT NULL COMMENT '回传结论 PASS/FAIL',
    status        VARCHAR(20) NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS/PARTIAL/FAILED',
    message       VARCHAR(500)         DEFAULT NULL COMMENT '同步说明',
    create_time   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    tenant_id     BIGINT      NOT NULL DEFAULT 1 COMMENT '所属租户',
    PRIMARY KEY (id),
    KEY idx_sync_item_log (log_id),
    KEY idx_sync_item_batch (project_batch),
    KEY idx_sync_item_tenant (tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '数据对接同步项目明细';

INSERT INTO biz_sync_log_item (log_id, status, message, create_time, tenant_id)
SELECT l.id, l.status, l.message, l.create_time, l.tenant_id
FROM biz_sync_log l
WHERE NOT EXISTS (SELECT 1 FROM biz_sync_log_item i WHERE i.log_id = l.id);
