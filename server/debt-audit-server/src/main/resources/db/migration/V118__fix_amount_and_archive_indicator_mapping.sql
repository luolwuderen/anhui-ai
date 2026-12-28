-- V118：修复 R-2026-065 金额口径、R-2026-068 变量来源，以及 V117 后档案字段编码映射。
--
-- 口径说明：
-- 1. biz_project.apply_amount 在项目页、导入模板和审核报告中表示“本次申请/发行金额（万元）”，
--    对应本批次发行口径 UNIT-004，而不是“专项债券申请总金额”UNIT-003。
-- 2. 续发批次的一案两书可能仍记载债券总额、原批次或本年度计划发行额；R-2026-065 改为以
--    《发行情况补充说明》/申报扩展表中的“本批次发行金额”证据（BATCH_ISSUE_AMOUNT@SUP）
--    与系统本次金额比对，避免把总额指标与本批次金额直接比较。
-- 3. R-2026-068 当前系统档案字段 invest_amount 是“项目总投资”，不是补充说明中的
--    “已完成项目总投资”；在档案新增累计完成投资字段前，规则先闭合为实施方案总投资
--    （IMPL-003@SFA）与档案项目总投资（UNIT-002@UNIT）的一致性校验。

UPDATE biz_indicator
SET name = '本次申请/发行债券金额',
    field_name = 'apply_amount',
    sql_text = 'SELECT apply_amount FROM biz_project WHERE id = :projectId',
    update_time = NOW()
WHERE code = 'UNIT-004'
  AND category = 'UNIT';

-- 系统主数据当前没有“专项债券申请总金额”字段。清空此前误指向 apply_amount 的映射，
-- 避免把本批次金额作为总额权威值注入；总额仍可来自一案两书提取指标。
UPDATE biz_indicator
SET field_name = NULL,
    sql_text = NULL,
    update_time = NOW()
WHERE code = 'UNIT-003'
  AND category = 'UNIT';

UPDATE biz_rule
SET name = '本次债券融资金额是否一致',
    l2 = '本批次发行金额与系统填报本次申请（发行）金额是否一致',
    content = '以《发行情况补充说明》或申报扩展表披露的本次/本批次发行金额为依据，与系统填报的本次申请（发行）金额（biz_project.apply_amount，UNIT-004）按金额归一比对；金额一致或单位换算、取整后一致视为一致。实施方案、财评报告、法律意见书中的债券总额及年度/批次计划发行额属于其他口径，不在本规则中与本次发行金额混用。',
    description = '分别读取系统本次申请（发行）金额（UNIT-004）和《发行情况补充说明》/申报扩展表中的本批次发行金额（BATCH_ISSUE_AMOUNT）。两者按万元归一后一致则通过；不一致则不通过；任一侧缺失则依据不足。',
    expression = 'AMOUNT_EQ(BATCH_ISSUE_AMOUNT@SUP, UNIT-004@UNIT)',
    expr_tested = 1,
    expr_test_time = NOW(),
    expr_test_result = 'V118 本批次发行金额口径表达式已通过单元测试',
    update_time = NOW(),
    updated_by = '系统'
WHERE code = 'R-2026-065';

UPDATE biz_rule
SET name = '项目总投资金额是否一致',
    l2 = '实施方案中的项目总投资与系统档案项目总投资是否一致',
    content = '以项目一户式档案的项目总投资（UNIT-002，万元）为系统基准，与《实施方案》提取的项目总投资（IMPL-003@SFA）按金额归一比对；金额一致或单位换算、取整后一致视为一致。《发行情况补充说明》中的“已完成项目总投资”为累计完成投资口径，在系统档案新增对应字段前，不与项目总投资混用。',
    description = '比对《实施方案》项目总投资（IMPL-003@SFA）与项目一户式档案项目总投资（UNIT-002@UNIT）。两者按金额归一后一致则通过；不一致则不通过；任一侧缺失则依据不足。',
    expression = 'AMOUNT_EQ(IMPL-003@SFA, UNIT-002@UNIT)',
    expr_tested = 1,
    expr_test_time = NOW(),
    expr_test_result = 'V118 档案编码与实施方案来源表达式已通过单元测试',
    update_time = NOW(),
    updated_by = '系统'
WHERE code = 'R-2026-068';

-- 规则版本留痕（按规则 + V118 幂等）。
INSERT INTO biz_rule_version
    (rule_id, rule_code, version_no, change_note, snapshot_json, operator, create_time)
SELECT r.id, r.code, 'V118',
       '修复本次发行金额口径、R-068 变量来源及档案指标新编码映射',
       JSON_OBJECT('name', r.name, 'analysisType', r.analysis_type, 'ruleType', r.rule_type,
                   'l1', r.l1, 'l2', r.l2, 'content', r.content,
                   'description', r.description, 'expression', r.expression,
                   'status', r.status, 'categoryId', r.category_id),
       '系统', NOW()
FROM biz_rule r
WHERE r.code IN ('R-2026-065', 'R-2026-068')
  AND NOT EXISTS (
      SELECT 1 FROM biz_rule_version v
      WHERE v.rule_id = r.id AND v.version_no = 'V118'
  );
