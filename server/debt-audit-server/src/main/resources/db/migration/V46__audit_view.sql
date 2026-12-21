-- ============================================================
-- V46 审计工作台：检索视图保存与复用（需求 3.8（4）深化）
-- 说明：视图面向审计管理员共享，名称全局唯一；同一时刻仅允许一个默认视图
-- ============================================================

CREATE TABLE IF NOT EXISTS sys_audit_view (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    view_name   VARCHAR(32) NOT NULL COMMENT '视图名称，审计管理员之间共享',
    keyword     VARCHAR(128)         DEFAULT NULL COMMENT '检索关键字',
    module      VARCHAR(64)          DEFAULT NULL COMMENT '模块筛选',
    username    VARCHAR(64)          DEFAULT NULL COMMENT '操作人筛选',
    result      VARCHAR(16)          DEFAULT NULL COMMENT '结果筛选 SUCCESS/FAIL',
    start_date  DATE                 DEFAULT NULL COMMENT '起始日期',
    end_date    DATE                 DEFAULT NULL COMMENT '结束日期',
    is_default  TINYINT     NOT NULL DEFAULT 0 COMMENT '是否默认视图 1/0',
    create_by   VARCHAR(64) NOT NULL COMMENT '创建人',
    create_time DATETIME    NOT NULL COMMENT '创建时间',
    update_time DATETIME             DEFAULT NULL COMMENT '最近更新或设为默认时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_audit_view_name (view_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '审计工作台检索视图';
