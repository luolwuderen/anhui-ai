-- ============================================================
-- V89 Dify 编排页同源代理与工具接口
-- 1) 参数落 sys_param（category=WORKFLOW）：代理开关/目标/前缀策略、工具接口令牌
-- 2) 注册工作流节点类型字典 dify，供本地画布把 Dify 应用当节点调用
-- 说明：全部 INSERT IGNORE / NOT EXISTS，脚本可重复执行；不改动 V88 已落库数据
-- ============================================================

INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('dify.proxy.enabled', '启用 Dify 同源代理', 'false', 'false', 'SWITCH', 'WORKFLOW', '开启后编排页嵌入本站 /dify/**，由后端转发到 Dify，避免跨域 iframe 与端口暴露'),
('dify.proxy.target', 'Dify 代理转发目标', '', '', 'TEXT', 'WORKFLOW', '后端转发目标，例如 http://127.0.0.1:8088；留空回落 dify.console.base-url'),
('dify.proxy.strip-prefix', '代理去掉 /dify 前缀', 'false', 'false', 'SWITCH', 'WORKFLOW', '仅当 Dify Web 未按子路径 /dify 构建时开启；默认保留前缀转发'),
('dify.tool.token', 'Dify 工具接口令牌', '', '', 'TEXT', 'WORKFLOW', 'Dify 自定义工具回调本系统时的静态令牌，通过 X-Dify-Tool-Token 或 Bearer 传递，留空表示关闭工具接口');

INSERT INTO `sys_dict_item` (`type_code`, `code`, `name`, `sort`, `status`, `remark`)
SELECT 'workflow_node_type', 'dify', 'Dify 工作流', 18, 1, '#0891B2' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_item` WHERE `type_code` = 'workflow_node_type' AND `code` = 'dify');
