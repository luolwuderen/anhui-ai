-- ============================================================
-- V122 AgentWork 工作流应用页嵌入入口
-- 1) 在“工作流配置”(parent_id=14) 下新增“工作流应用”菜单
-- 2) 复用 workflow:design 权限，并授权给已有“流程编排”菜单的角色
-- 3) 增加 AgentWork 门户地址、嵌入开关、HMAC 密钥和票据有效期参数
-- 说明：菜单按 path 判重，参数使用 INSERT IGNORE，脚本可重复执行。
-- ============================================================

INSERT INTO sys_menu (parent_id, name, type, path, component, perm, icon, sort, visible, status)
SELECT 14, '工作流应用', 'C', '/workflow/apps', 'workflow/apps', 'workflow:design', NULL, 0, 1, 1
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE path = '/workflow/apps'
);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT rm.role_id, apps.id
FROM sys_menu apps
JOIN sys_menu design ON design.path = '/workflow/design'
JOIN sys_role_menu rm ON rm.menu_id = design.id
WHERE apps.path = '/workflow/apps';

INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('agentwork.embed.enabled', '启用工作流应用嵌入', 'false', 'false', 'SWITCH', 'WORKFLOW', '开启后可从工作流应用菜单签发短期票据并嵌入 AgentWork 门户'),
('agentwork.portal.base-url', 'AgentWork 门户地址', 'http://8.130.28.100:3000', 'http://8.130.28.100:3000', 'TEXT', 'WORKFLOW', '浏览器访问的 AgentWork 地址，页面路径为 /szagent/dashboard'),
('agentwork.embed.secret', 'AgentWork 嵌入票据密钥', '', '', 'TEXT', 'WORKFLOW', '与 AgentWork 环境变量 EMBED_TICKET_SECRET 保持一致的 HMAC 密钥；也可用 AGENTWORK_EMBED_SECRET 环境变量覆盖'),
('agentwork.embed.ticket-ttl-seconds', 'AgentWork 票据有效期（秒）', '60', '60', 'NUMBER', 'WORKFLOW', '嵌入票据有效期，取值 30—300 秒，票据一次性使用');
