-- ============================================================
-- V51 审计工作台：自定义异常规则集（需求 3.8（4）深化）
-- 说明：在系统阈值参数之外，支持按指标 + 比较符 + 阈值配置多条规则，
--       评估时对当前区间指标逐条判定是否命中，仅影响提示不改变日志数据
-- ============================================================

CREATE TABLE IF NOT EXISTS sys_audit_rule (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    name        VARCHAR(64)   NOT NULL COMMENT '规则名称',
    metric      VARCHAR(32)   NOT NULL COMMENT '指标：TOTAL/FAIL_COUNT/FAIL_RATE/NIGHT_COUNT/OPERATOR_COUNT/MODULE_COUNT',
    comparator  VARCHAR(8)    NOT NULL COMMENT '比较符：GTE/GT/LTE/LT/EQ',
    threshold   DECIMAL(18,2) NOT NULL COMMENT '阈值',
    enabled     TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '是否启用',
    created_by  VARCHAR(64)   NOT NULL COMMENT '创建人',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_audit_rule_enabled (enabled)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '审计自定义异常规则';
