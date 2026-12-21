-- ============================================================
-- V15 规则三态结论字典
-- 规则测试、用例期望结论、AI 试跑统一从字典取名称，避免前端回退原始 code。
-- 可重复执行
-- ============================================================

INSERT IGNORE INTO sys_dict_type (code, name, status)
VALUES ('rule_conclusion', '规则结论', 1);

INSERT IGNORE INTO sys_dict_item (type_code, code, name, sort, status, remark) VALUES
('rule_conclusion', 'PASS', '建议通过', 1, 1, 'green'),
('rule_conclusion', 'FAIL', '建议不通过', 2, 1, 'red'),
('rule_conclusion', 'INSUFFICIENT', '依据不足', 3, 1, 'amber');
