-- ============================================================
-- V91 Dify 工具令牌平滑轮换
-- 新增 dify.tool.token.previous：令牌轮换窗口期内允许上一版令牌；
-- 生产环境优先使用环境变量 DIFY_TOOL_TOKEN / DIFY_TOOL_TOKEN_PREVIOUS
-- 或 K8s Secret 覆盖，数据库值可留空。
-- 幂等：INSERT IGNORE，可重复执行。
-- ============================================================

INSERT IGNORE INTO sys_param
    (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES
    ('dify.tool.token.previous', 'Dify 工具接口旧令牌（轮换期）', '', '', 'TEXT', 'WORKFLOW',
     '仅用于令牌轮换过渡：当前 dify.tool.token（或 DIFY_TOOL_TOKEN）之外，同时接受此旧令牌；轮换完成后应清空。');
