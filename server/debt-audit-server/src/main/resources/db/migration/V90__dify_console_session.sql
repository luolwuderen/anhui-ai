-- ============================================================
-- V90 Dify 控制台免登录嵌入
-- 1) 新增 dify.console.username / dify.console.password：
--    后端同源代理用该账号自动登录 Dify 控制台并注入会话 Cookie，
--    用户登录本系统后进入编排页无需再登录 Dify
-- 2) 幂等：INSERT IGNORE，可重复执行
-- ============================================================

INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('dify.console.username', 'Dify 控制台账号', '', '', 'TEXT', 'WORKFLOW', '同源代理自动登录 Dify 控制台使用的账号；配置后嵌入编排页无需再登录 Dify'),
('dify.console.password', 'Dify 控制台口令', '', '', 'TEXT', 'WORKFLOW', '同源代理自动登录口令，仅后端使用，接口不回传明文');
