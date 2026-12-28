-- ============================================================
-- V114 工作流通用节点（Dify 对齐第一批）
--   新增 http / template / aggregator / assigner / listop 节点字典
--   AI 节点名称对齐为“LLM 模型调用”（编码 ai 与执行链路不变）
--   新增 HTTP 节点目标主机白名单参数 workflow.http.allowed-hosts
-- 说明：脚本可重复执行；不预置流程与运行数据。
-- ============================================================

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_node_type', 'http', 'HTTP 请求', 19, 1, '#2563EB' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_node_type' AND code = 'http');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_node_type', 'template', '模板转换', 20, 1, '#0284C7' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_node_type' AND code = 'template');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_node_type', 'aggregator', '变量聚合器', 21, 1, '#7C3AED' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_node_type' AND code = 'aggregator');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_node_type', 'assigner', '变量赋值', 22, 1, '#B45309' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_node_type' AND code = 'assigner');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_node_type', 'listop', '列表操作', 23, 1, '#0F766E' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_node_type' AND code = 'listop');

UPDATE sys_dict_item
SET name = 'LLM 模型调用'
WHERE type_code = 'workflow_node_type'
  AND code = 'ai'
  AND name = 'AI 推理';

INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('workflow.http.allowed-hosts', '工作流 HTTP 节点允许访问的主机白名单', '', '', 'TEXT', 'WORKFLOW',
 '逗号分隔，支持精确主机（api.example.com、127.0.0.1）与域名后缀（.example.com）。默认空=禁止 HTTP 节点发起请求；显式列入内网主机/IP 后才允许访问对应内网地址，云元数据地址始终拦截。');
