-- ============================================================
-- V70 工作流异步执行：运行状态补充「运行中 / 已取消 / 已中断」
-- 说明：脚本可重复执行；历史记录状态（SUCCESS/PARTIAL/FAILED/PAUSED）不受影响
-- ============================================================

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_run_status', 'RUNNING', '运行中', 5, 1, 'blue' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_run_status' AND code = 'RUNNING');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_run_status', 'CANCELLED', '已取消', 6, 1, 'gray' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_run_status' AND code = 'CANCELLED');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_run_status', 'INTERRUPTED', '已中断', 7, 1, 'amber' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_run_status' AND code = 'INTERRUPTED');
