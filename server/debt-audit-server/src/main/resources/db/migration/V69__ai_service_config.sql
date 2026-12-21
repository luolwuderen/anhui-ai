-- ============================================================
-- V69 AI 服务配置（文档解析 / 解析小模型 / 文本向量）
-- 1) 平台级服务配置表（含 SM4 密文密钥，不参与租户行级隔离）
-- 2) 三类服务种子：地址与密钥留空表示未接入，继续本地降级
-- 3) 「AI 服务配置」页面与按钮权限
-- 说明：脚本可重复执行，不预置任何密钥明文
-- ============================================================

CREATE TABLE IF NOT EXISTS sys_ai_service (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    service_code VARCHAR(32) NOT NULL COMMENT '服务编码：parse / small-model / similarity',
    service_name VARCHAR(64) NOT NULL COMMENT '服务名称',
    base_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '服务接入地址，空表示未接入',
    api_key_cipher VARCHAR(1024) NOT NULL DEFAULT '' COMMENT 'API Key 密文（enc: 前缀，SM4-CBC），空表示服务无需鉴权',
    config_json TEXT NULL COMMENT '模型名与阈值等扩展配置 JSON',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用：1 启用 0 停用',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    update_time DATETIME NULL COMMENT '最近修改时间',
    UNIQUE KEY uk_ai_service_code (service_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'AI 服务接入配置';

INSERT IGNORE INTO sys_ai_service
(service_code, service_name, base_url, api_key_cipher, config_json, enabled, remark, update_time)
VALUES
('parse', '文档解析服务', '', '', '{"model":""}', 1, 'OCR / 版面 / 表格 / 印章解析，POST {base-url}/parse', NOW()),
('small-model', '解析小模型服务', '', '', '{"classifyModel":"ERNIE-3.0-Tiny","sensitiveModel":"ERNIE-3.0-Tiny","multimodalModel":"Qwen2.5-VL-3B"}', 1, '文档分类 / 敏感词 / 多模态理解，OpenAI 兼容 /chat/completions', NOW()),
('similarity', '文本向量服务', '', '', '{"model":"bge-small-zh","threshold":0.82}', 1, '语义相似度，OpenAI 兼容 /embeddings', NOW());

-- 页面与按钮权限
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(97, 90, 'AI 服务配置', 'C', '/ai/service-config', 'ai/serviceConfig', 'ai:service:view', NULL, 7, 1, 1),
(9701, 97, '维护 AI 服务配置', 'B', NULL, NULL, 'ai:service:manage', NULL, 1, 0, 1);

-- 角色授权：系统管理员、安全管理员可维护，审计管理员只读
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 97), (1, 9701),
(2, 97), (2, 9701),
(3, 97);
