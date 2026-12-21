-- ============================================================
-- V83 编排节点补充：文件读取（file）与项目知识库（kb）
-- 说明：脚本可重复执行；仅补充节点类型字典，不预置流程与运行数据
-- ============================================================

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_node_type', 'file', '文件读取', 16, 1, '#0F766E' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_node_type' AND code = 'file');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_node_type', 'kb', '项目知识库', 17, 1, '#7E22CE' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_node_type' AND code = 'kb');
