-- ============================================================
-- V64 DeepSeek / Qwen 双供应商模型接入
-- 1) 平台级供应商配置表（含 SM4 密文密钥，不参与租户行级隔离）
-- 2) 场景 → 供应商覆盖表（空值表示跟随全局默认）
-- 3) 全局默认供应商参数（category=AI，复用系统参数体系）
-- 4) 「模型接入」页面与按钮权限
-- 说明：脚本可重复执行，不预置任何密钥明文
-- ============================================================

CREATE TABLE IF NOT EXISTS sys_ai_provider (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    provider_code VARCHAR(32) NOT NULL COMMENT '供应商编码：deepseek / qwen',
    provider_name VARCHAR(64) NOT NULL COMMENT '供应商名称',
    base_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT 'OpenAI 兼容地址',
    api_key_cipher VARCHAR(1024) NOT NULL DEFAULT '' COMMENT 'API Key 密文（enc: 前缀，SM4-CBC）',
    fast_model VARCHAR(64) NOT NULL DEFAULT '' COMMENT '快通道模型',
    main_model VARCHAR(64) NOT NULL DEFAULT '' COMMENT '主力研判模型',
    review_model VARCHAR(64) NOT NULL DEFAULT '' COMMENT '高风险复核模型',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用：1 启用 0 停用',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    update_time DATETIME NULL COMMENT '最近修改时间',
    UNIQUE KEY uk_ai_provider_code (provider_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'AI 供应商接入配置';

CREATE TABLE IF NOT EXISTS sys_ai_scene_route (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    scene VARCHAR(32) NOT NULL COMMENT '调用场景：fragment/indicator/rule/rule_review/report/qa/similarity',
    provider_code VARCHAR(32) NOT NULL DEFAULT '' COMMENT '指定供应商，空表示跟随全局',
    update_time DATETIME NULL COMMENT '最近修改时间',
    UNIQUE KEY uk_ai_scene (scene)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'AI 场景供应商路由';

-- 两家供应商种子：地址与模型为官方默认值，密钥留空表示待现场录入
INSERT IGNORE INTO sys_ai_provider
(provider_code, provider_name, base_url, api_key_cipher, fast_model, main_model, review_model, enabled, remark, update_time)
VALUES
('deepseek', 'DeepSeek', 'https://api.deepseek.com/v1', '', 'deepseek-chat', 'deepseek-chat', 'deepseek-reasoner', 1, '深度求索官方 OpenAI 兼容接口', NOW()),
('qwen', '通义千问', 'https://dashscope.aliyuncs.com/compatible-mode/v1', '', 'qwen-turbo', 'qwen-plus', 'qwen-max', 1, '阿里云百炼 OpenAI 兼容接口', NOW());

-- 场景路由初始全部跟随全局
INSERT IGNORE INTO sys_ai_scene_route (scene, provider_code, update_time) VALUES
('fragment', '', NOW()),
('indicator', '', NOW()),
('rule', '', NOW()),
('rule_review', '', NOW()),
('report', '', NOW()),
('qa', '', NOW()),
('similarity', '', NOW());

-- 全局默认供应商参数
INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('ai.provider.active', '当前生效模型供应商', 'deepseek', 'deepseek', 'TEXT', 'AI', '全局默认模型供应商，可填 deepseek / qwen；场景路由未单独指定时生效');

-- 页面与按钮权限
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(96, 90, '模型接入', 'C', '/ai/model-access', 'ai/modelAccess', 'ai:model:view', NULL, 6, 1, 1),
(9601, 96, '维护模型接入', 'B', NULL, NULL, 'ai:model:manage', NULL, 1, 0, 1);

-- 角色授权：系统管理员、安全管理员可维护，审计管理员只读
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 96), (1, 9601),
(2, 96), (2, 9601),
(3, 96);
