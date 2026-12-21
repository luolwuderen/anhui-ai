-- ============================================================
-- V14 项目结论取值与判定规则对齐
-- V13 中项目结论取值顺序为 PC-01 建议不通过 / PC-02 依据不足 / PC-03 建议通过，
-- 判定规则按「不通过 → 依据不足 → 兜底通过」重新映射，保证结论名称与判定语义一致。
-- 可重复执行
-- ============================================================

UPDATE biz_rule_project_rule
SET conclusion = 'PC-03'
WHERE is_backup = 1
  AND conclusion = 'PC-01';

UPDATE biz_rule_project_rule
SET conclusion = 'PC-01'
WHERE is_backup = 0
  AND conds_json LIKE '%fail_cnt%';

UPDATE biz_rule_project_rule
SET conclusion = 'PC-02'
WHERE is_backup = 0
  AND conds_json LIKE '%na_cnt%';
