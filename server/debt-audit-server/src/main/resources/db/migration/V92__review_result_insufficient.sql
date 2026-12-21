-- ============================================================
-- V92 人工复核整体结论补充“依据不足”
-- 与单项目 AI 审核结论 task_audit_result 的 INSUFFICIENT 口径对齐。
-- 幂等：按 type_code + code 判断，可重复执行。
-- ============================================================

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'task_review_result', 'INSUFFICIENT', '依据不足', 3, 1, NULL
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item
    WHERE type_code = 'task_review_result' AND code = 'INSUFFICIENT'
);
