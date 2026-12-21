-- ============================================================
-- V62 开放接口与文档（T11-13）
-- 1. 开放应用 sys_open_app：AppKey/AppSecret 凭据、绑定租户、限流额度
-- 2. 调用日志 sys_open_api_log：按应用与时间检索，支持保留期清理
-- 3. 幂等记录 sys_open_idempotent：写接口按 requestId 防重复提交
-- 4. 开放接口参数（令牌有效期、限流窗口与默认额度、日志保留天数）
-- 5. 开放应用菜单与按钮权限点
-- 说明：三张表均为新建，CREATE TABLE IF NOT EXISTS + INSERT IGNORE 可重复执行
-- ============================================================

-- 1. 开放应用（平台级表，显式记录绑定租户，不参与行级隔离）
CREATE TABLE IF NOT EXISTS sys_open_app (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '开放应用主键',
    app_key VARCHAR(64) NOT NULL COMMENT '应用标识，对外暴露',
    app_secret_hash CHAR(64) NOT NULL COMMENT '应用密钥哈希（SHA-256，不存明文）',
    app_name VARCHAR(100) NOT NULL COMMENT '应用名称',
    tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '绑定租户，调用时按该租户取数',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '0 停用 1 启用',
    rate_limit_qps INT DEFAULT NULL COMMENT '每个限流窗口允许的请求数，空则回落参数默认值',
    remark VARCHAR(255) DEFAULT NULL COMMENT '备注',
    create_by BIGINT DEFAULT NULL COMMENT '创建人',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    last_access_time DATETIME DEFAULT NULL COMMENT '最近一次调用时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_open_app_key (app_key),
    KEY idx_open_app_tenant (tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '开放应用';

-- 2. 开放接口调用日志（保留近 N 天，超期由定时任务清理）
CREATE TABLE IF NOT EXISTS sys_open_api_log (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '日志主键',
    app_key VARCHAR(64) NOT NULL COMMENT '调用方应用标识',
    tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '调用所属租户',
    method VARCHAR(10) NOT NULL COMMENT 'HTTP 方法',
    path VARCHAR(255) NOT NULL COMMENT '请求路径',
    status INT NOT NULL COMMENT '响应状态码',
    duration_ms INT NOT NULL DEFAULT 0 COMMENT '耗时（毫秒）',
    ip VARCHAR(64) DEFAULT NULL COMMENT '调用方 IP',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '调用时间',
    PRIMARY KEY (id),
    KEY idx_open_log_app_time (app_key, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '开放接口调用日志';

-- 3. 写接口幂等记录（同一应用下 requestId 唯一）
CREATE TABLE IF NOT EXISTS sys_open_idempotent (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    app_key VARCHAR(64) NOT NULL COMMENT '调用方应用标识',
    request_id VARCHAR(64) NOT NULL COMMENT '调用方幂等键',
    api VARCHAR(120) NOT NULL COMMENT '接口路径',
    result_id BIGINT DEFAULT NULL COMMENT '首次处理产生的业务主键',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_open_idem (app_key, request_id),
    KEY idx_open_idem_time (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '开放接口幂等记录';

-- 4. 开放接口参数（默认租户出厂值，其他租户可覆盖）
INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('open.api.token.expire.minutes', '开放接口令牌有效期（分钟）', '30', '30', 'NUMBER', '开放接口', 'access_token 有效期，取值 1—1440，过期需重新换取'),
('open.api.rate.limit.default', '开放接口默认限流额度', '60', '60', 'NUMBER', '开放接口', '应用未单独设置额度时，每个限流窗口允许的请求数，取值 1—10000'),
('open.api.rate.limit.window.seconds', '开放接口限流窗口（秒）', '60', '60', 'NUMBER', '开放接口', '限流统计窗口长度，取值 1—3600；窗口为 60 秒时额度等价于 QPS'),
('open.api.log.retention.days', '开放接口调用日志保留天数', '30', '30', 'NUMBER', '开放接口', '超期日志由定时清理任务删除，取值 1—365');

-- 5. 开放应用菜单与按钮权限点（授予系统管理员）
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5020, 50, '开放应用', 'C', '/system/open-app', 'system/openApp', 'system:openapp:list', NULL, 12, 1, 1),
(5021, 5020, '新建开放应用', 'B', NULL, NULL, 'system:openapp:create', NULL, 1, 0, 1),
(5022, 5020, '修改开放应用', 'B', NULL, NULL, 'system:openapp:update', NULL, 2, 0, 1),
(5023, 5020, '重置应用密钥', 'B', NULL, NULL, 'system:openapp:secret', NULL, 3, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 5020), (1, 5021), (1, 5022), (1, 5023);
