-- ============================================================
-- V49 审计工作台：审计摘要报告归档（需求 3.8（4）深化）
-- 说明：摘要生成即存档自包含 HTML 与生成口径，支持回看历史报告并再次下载
-- ============================================================

CREATE TABLE IF NOT EXISTS sys_audit_report (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    title        VARCHAR(64)  NOT NULL COMMENT '报告标题',
    range_label  VARCHAR(64)  NOT NULL COMMENT '统计区间展示文案',
    keyword      VARCHAR(128)          DEFAULT NULL COMMENT '检索关键字',
    module       VARCHAR(64)           DEFAULT NULL COMMENT '模块筛选',
    username     VARCHAR(64)           DEFAULT NULL COMMENT '操作人筛选',
    result       VARCHAR(16)           DEFAULT NULL COMMENT '结果筛选 SUCCESS/FAIL',
    start_date   DATE                  DEFAULT NULL COMMENT '起始日期',
    end_date     DATE                  DEFAULT NULL COMMENT '结束日期',
    total_count  BIGINT       NOT NULL DEFAULT 0 COMMENT '日志总数',
    fail_count   BIGINT       NOT NULL DEFAULT 0 COMMENT '失败操作数',
    html_content LONGTEXT     NOT NULL COMMENT '自包含 HTML 报告内容',
    generated_by VARCHAR(64)  NOT NULL COMMENT '生成人',
    create_time  DATETIME     NOT NULL COMMENT '生成时间',
    PRIMARY KEY (id),
    KEY idx_audit_report_time (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '审计摘要报告归档';
