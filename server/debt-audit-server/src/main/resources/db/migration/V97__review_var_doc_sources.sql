-- ============================================================
-- V97：补充第三、四批规则变量来源字典
-- ============================================================

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'rule_var_doc', 'BUD', '收支预算表', 6, 1, '项目年度收支、融资还本、现金结存及覆盖倍数明细'
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item WHERE type_code = 'rule_var_doc' AND code = 'BUD'
);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'rule_var_doc', 'REV', '收入测算明细', 7, 1, '23类收入年度测算因子、依据、基准和申报金额明细'
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item WHERE type_code = 'rule_var_doc' AND code = 'REV'
);
