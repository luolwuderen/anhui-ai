-- ============================================================
-- V42 工作流画布交互增强：补齐画布配置项与节点追踪状态字典
-- 说明：字典项按 (type_code, code) 判重，可重复执行
-- ============================================================

INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('workflow_cond_mode', '工作流条件分支路由模式', 1),
('workflow_node_status', '工作流节点执行状态', 1);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_cond_mode', 'EXCLUSIVE', '单路路由（命中首个分支）', 1, 1, 'blue' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_cond_mode' AND code = 'EXCLUSIVE');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_cond_mode', 'MULTI', '多路分发（命中分支并行执行）', 2, 1, 'purple' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_cond_mode' AND code = 'MULTI');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_node_status', 'SUCCESS', '成功', 1, 1, 'green' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_node_status' AND code = 'SUCCESS');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_node_status', 'FAILED', '失败', 2, 1, 'red' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_node_status' AND code = 'FAILED');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_node_status', 'SKIPPED', '已跳过', 3, 1, 'gray' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_node_status' AND code = 'SKIPPED');
