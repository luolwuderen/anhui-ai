-- ============================================================
-- V48 审计工作台：对象风险核查处置（需求 3.8（4）深化）
-- 说明：按模块 + 操作对象记录处置状态、说明与处置人，形成发现→处置→复核闭环
-- ============================================================

CREATE TABLE IF NOT EXISTS sys_audit_disposal (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    module      VARCHAR(64)  NOT NULL COMMENT '操作对象所属模块',
    target      VARCHAR(120) NOT NULL COMMENT '操作对象',
    status      VARCHAR(16)  NOT NULL COMMENT '处置状态 FOLLOW_UP/CONFIRMED/FALSE_POSITIVE',
    remark      VARCHAR(255)          DEFAULT NULL COMMENT '处置说明',
    handler     VARCHAR(64)  NOT NULL COMMENT '处置人',
    handle_time DATETIME     NOT NULL COMMENT '处置时间',
    create_time DATETIME     NOT NULL COMMENT '首次登记时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_audit_disposal_object (module, target),
    KEY idx_audit_disposal_time (handle_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '审计对象核查处置';
