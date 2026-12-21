-- ============================================================
-- V47 审计工作台：导出能力增强（需求 3.8（4）深化）
-- 说明：记录每次导出的范围、筛选条件、条数与操作人，供留痕核对与重新导出
-- ============================================================

CREATE TABLE IF NOT EXISTS sys_audit_export (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    scope       VARCHAR(16)  NOT NULL COMMENT '导出范围 ALL/FAIL/NIGHT',
    scope_label VARCHAR(32)  NOT NULL COMMENT '导出范围中文名',
    keyword     VARCHAR(128)          DEFAULT NULL COMMENT '检索关键字',
    module      VARCHAR(64)           DEFAULT NULL COMMENT '模块筛选',
    username    VARCHAR(64)           DEFAULT NULL COMMENT '操作人筛选',
    result      VARCHAR(16)           DEFAULT NULL COMMENT '结果筛选 SUCCESS/FAIL',
    start_date  DATE                  DEFAULT NULL COMMENT '起始日期',
    end_date    DATE                  DEFAULT NULL COMMENT '结束日期',
    row_count   INT          NOT NULL DEFAULT 0 COMMENT '导出条数',
    file_name   VARCHAR(128) NOT NULL COMMENT '导出文件名',
    operator    VARCHAR(64)  NOT NULL COMMENT '导出人',
    create_time DATETIME     NOT NULL COMMENT '导出时间',
    PRIMARY KEY (id),
    KEY idx_audit_export_time (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '审计日志导出记录';
