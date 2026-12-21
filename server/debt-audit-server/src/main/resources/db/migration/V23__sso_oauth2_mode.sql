-- 统一身份认证切换为 OAuth2 / OIDC 授权码模式（可重复执行）
-- 真实地址与凭据由运维在 sys_param 中填写，或通过环境变量 SSO_CLIENT_SECRET 注入 client_secret。

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.mode', '统一身份认证模式', 'OAUTH2', 'OAUTH2', 'TEXT', 'API',
        'MOCK 演示；REDIRECT 票据回跳；OAUTH2 生产授权码模式')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        param_value = VALUES(param_value),
                        default_value = VALUES(default_value),
                        remark = VALUES(remark);

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.oauth2.authorize-url', 'OAuth2 授权端点', '', '', 'TEXT', 'API',
        '省平台授权地址，如 https://sso.example.gov.cn/oauth2/authorize')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        remark = VALUES(remark);

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.oauth2.token-url', 'OAuth2 令牌端点', '', '', 'TEXT', 'API',
        '授权码换令牌地址，如 https://sso.example.gov.cn/oauth2/token')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        remark = VALUES(remark);

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.oauth2.userinfo-url', 'OAuth2 用户信息端点', '', '', 'TEXT', 'API',
        '以 Bearer 令牌获取用户信息；留空时改为解析 id_token 载荷')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        remark = VALUES(remark);

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.oauth2.client-id', 'OAuth2 客户端标识', '', '', 'TEXT', 'API', '省平台分配的应用 client_id')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        remark = VALUES(remark);

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.oauth2.client-secret', 'OAuth2 客户端密钥', '', '', 'TEXT', 'API',
        '生产建议用环境变量 SSO_CLIENT_SECRET 注入，优先级高于本参数')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        remark = VALUES(remark);

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.oauth2.scope', 'OAuth2 授权范围', 'openid profile', 'openid profile', 'TEXT', 'API',
        '按省平台要求填写，多个范围以空格分隔')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        default_value = VALUES(default_value),
                        remark = VALUES(remark);

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.oauth2.username-field', 'OAuth2 账号字段', 'preferred_username', 'preferred_username', 'TEXT', 'API',
        'userinfo 或 id_token 中的账号字段，常见为 preferred_username、sub、uid')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        default_value = VALUES(default_value),
                        remark = VALUES(remark);

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.oauth2.client-auth', 'OAuth2 客户端认证方式', 'POST', 'POST', 'TEXT', 'API',
        'POST：client_secret 放表单；BASIC：使用 Basic 认证头')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        default_value = VALUES(default_value),
                        remark = VALUES(remark);
