-- ============================================================
-- V65 一体化债务系统对接配置
-- 1) 平台级对接配置表（地址、鉴权、超时、批量、开关；密钥 SM4 密文）
-- 2) 数据对接运行参数（category=SYNC）
-- 3) 对接配置维护权限
-- 说明：脚本可重复执行，不预置任何真实地址与密钥
-- ============================================================

CREATE TABLE IF NOT EXISTS sys_integration (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(32) NOT NULL COMMENT '对接编码，固定 integrated_debt',
    base_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '上游系统根地址',
    auth_type VARCHAR(20) NOT NULL DEFAULT 'HMAC' COMMENT 'HMAC/BEARER/NONE',
    app_key VARCHAR(128) NOT NULL DEFAULT '' COMMENT '应用标识',
    app_secret_cipher VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '应用密钥密文（enc: 前缀，SM4-CBC）',
    timeout_ms INT NOT NULL DEFAULT 10000 COMMENT '单次请求超时',
    batch_size INT NOT NULL DEFAULT 50 COMMENT '回传批量大小',
    enabled TINYINT NOT NULL DEFAULT 0 COMMENT '是否启用真实对接：1 启用 0 关闭',
    remark VARCHAR(255) NOT NULL DEFAULT '',
    update_time DATETIME NULL,
    UNIQUE KEY uk_integration_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '外部系统对接配置';

INSERT IGNORE INTO sys_integration
(code, base_url, auth_type, app_key, app_secret_cipher, timeout_ms, batch_size, enabled, remark, update_time)
VALUES
('integrated_debt', '', 'HMAC', '', '', 10000, 50, 0,
 '一体化债务系统对接配置；启用前需填写地址与密钥，密钥以 SM4 密文保存', NOW());

-- 参数分类「数据对接」
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'param_category', 'SYNC', '数据对接', 5, 1, 'cyan'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'param_category' AND code = 'SYNC');

-- 同步运行参数
INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('sync.pull.enabled', '启用定时抽取', '0', '0', 'SWITCH', 'SYNC', '1 启用，0 关闭；关闭后仅保留手动抽取'),
('sync.pull.cron', '抽取定时表达式', '0 0/30 * * * ?', '0 0/30 * * * ?', 'TEXT', 'SYNC', 'Spring cron，默认每 30 分钟'),
('sync.pull.page-size', '抽取分页大小', '100', '100', 'NUMBER', 'SYNC', '单页条数，服务层夹取到 1—500'),
('sync.push.retry-times', '回传重试次数', '3', '3', 'NUMBER', 'SYNC', '指数退避 1s/5s/15s，0 表示不重试');

-- 对接配置维护权限
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(1703, 17, '维护对接配置', 'B', NULL, NULL, 'sync:config', NULL, 3, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 1703), (4, 1703);
