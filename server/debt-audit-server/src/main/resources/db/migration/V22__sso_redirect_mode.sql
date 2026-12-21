-- M9 补丁：统一身份认证由演示模式切换为生产 REDIRECT 模式（可重复执行）
-- 切换后本地演示票据接口关闭，回跳票据由统一身份认证平台校验接口换取登录账号。

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.mode', '统一身份认证模式', 'REDIRECT', 'REDIRECT', 'TEXT', 'API',
        'MOCK 演示模式（本地联调用）；REDIRECT 生产跳转模式')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        param_value = VALUES(param_value),
                        default_value = VALUES(default_value),
                        remark = VALUES(remark);

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.verify-url', '统一身份认证票据校验地址', '', '', 'TEXT', 'API',
        'REDIRECT 模式下服务端以 appId + ticket 调用该接口换取登录账号；留空时统一身份认证登录不可用')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        remark = VALUES(remark);

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.verify-username-field', '票据校验账号字段', 'username', 'username', 'TEXT', 'API',
        '校验接口返回 JSON 中的账号字段名，自动兼容顶层及 data/result 包装')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        default_value = VALUES(default_value),
                        remark = VALUES(remark);

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.verify-timeout-ms', '票据校验超时（毫秒）', '5000', '5000', 'NUMBER', 'API',
        '调用统一身份认证票据校验接口的超时时间')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        default_value = VALUES(default_value),
                        remark = VALUES(remark);

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('sso.callback-url', '统一身份认证回调地址', '', '', 'TEXT', 'API',
        '回跳地址，生产环境填写公网绝对地址（如 https://audit.example.gov.cn/sso/callback）；留空时使用 /sso/callback')
ON DUPLICATE KEY UPDATE param_name = VALUES(param_name),
                        remark = VALUES(remark);
