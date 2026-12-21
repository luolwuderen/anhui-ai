-- ============================================================
-- V50 审计工作台：完整性校验快照趋势（需求 3.8（4）深化）
-- 说明：留存每次校验的条数、状态与断点，用于形成完整性趋势并标记恶化
-- ============================================================

CREATE TABLE IF NOT EXISTS sys_audit_integrity_snapshot (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    total           BIGINT       NOT NULL DEFAULT 0 COMMENT '日志总量',
    checked         BIGINT       NOT NULL DEFAULT 0 COMMENT '校验条数',
    linked_count    BIGINT       NOT NULL DEFAULT 0 COMMENT '链式一致条数',
    broken_count    BIGINT       NOT NULL DEFAULT 0 COMMENT '断点条数',
    first_broken_id BIGINT                DEFAULT NULL COMMENT '首个断点日志ID',
    break_ids       VARCHAR(1024)         DEFAULT NULL COMMENT '断点日志ID列表（逗号分隔）',
    genesis_ok      TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '创世哈希是否正常',
    limited         TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否仅校验最近N条',
    status          VARCHAR(8)   NOT NULL COMMENT '校验状态 PASS/FAIL',
    checked_at      DATETIME     NOT NULL COMMENT '校验时间',
    operator        VARCHAR(64)  NOT NULL COMMENT '留存人',
    PRIMARY KEY (id),
    KEY idx_audit_integrity_time (checked_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '审计哈希链完整性校验快照';
