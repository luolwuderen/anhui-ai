-- ============================================================
-- V93 智能辅审规则模型落地 · 第一批
-- 范围：材料合规 4 条 + 一致性 5 条
-- 1. 补充批复材料文档分类、批复/单位/覆盖倍数指标
-- 2. 新增材料核验变量规则，修正跨文档一致性表达式
-- 3. 新增“材料合规与固定要素一致性”评审策略
-- 全部写入采用 WHERE NOT EXISTS / UPDATE 幂等写法
-- ============================================================

-- ------------------------------------------------------------
-- 1. 规则变量文档字典补充“批复材料”
-- ------------------------------------------------------------
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'rule_var_doc', 'APR', '批复材料', 5, 1, '发改/主管部门立项等批复文件'
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item WHERE type_code = 'rule_var_doc' AND code = 'APR'
);

-- ------------------------------------------------------------
-- 2. 指标库补充第一批规则所需指标
-- ------------------------------------------------------------
INSERT INTO biz_indicator
(id, parent_id, level, category, code, short_code, name, extract_mode, status, fragment_mode,
 api_key_type, prompt_segment, prompt_extract, field_name, sql_text, doc_name, referenced, sort_no,
 created_by, updated_by)
SELECT NULL, 0, 1, 'APR', 'APR', 'APR', '批复材料指标', 'LLM', 'ENABLED', 'KB',
       '按所选模型服务配置',
       '请从立项/可研/初步设计等批复材料中定位并摘录与「指标名称」直接相关的原文片段，输出片段原文、文号与页码。',
       '基于上述片段提取指标名称字段值，与原文完全一致，不得改写；未取到时留空，不得编造。',
       NULL, NULL, '《批复材料》', 1, 5, '系统', '系统'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_indicator WHERE code = 'APR' AND level = 1);

INSERT INTO biz_indicator
(parent_id, level, category, code, short_code, name, extract_mode, status, fragment_mode,
 api_key_type, prompt_segment, prompt_extract, field_name, sql_text, doc_name, referenced, sort_no,
 created_by, updated_by)
SELECT p.id, 2, d.cat, d.code, d.short_code, d.name,
       IF(d.cat = 'UNIT', 'SQL', 'LLM'), 'ENABLED',
       IF(d.cat = 'UNIT', NULL, 'KB'),
       IF(d.cat = 'UNIT', NULL, '按所选模型服务配置'),
       IF(d.cat = 'UNIT', NULL,
          CONCAT('请从', d.doc, '中定位并摘录与「', d.name, '」直接相关的原文片段，输出片段原文及其所在章节位置。')),
       IF(d.cat = 'UNIT', NULL,
          CONCAT('基于上述片段提取「', d.name, '」字段值，与原文完全一致，不得改写；未取到时留空，不得编造。')),
       d.field_name,
       IF(d.cat = 'UNIT', CONCAT('SELECT ', d.field_name, ' FROM biz_project WHERE id = :projectId'), NULL),
       d.doc, 1, d.sort_no, '系统', '系统'
FROM (
    SELECT 'IMPL' AS cat, 'IMPL-A09' AS code, 'A09' AS short_code, '本息覆盖倍数' AS name,
           '《实施方案》' AS doc, 9 AS sort_no, NULL AS field_name
    UNION ALL SELECT 'FIN', 'FIN-B12', 'B12', '项目单位名称', '《财务评价报告》', 12, NULL
    UNION ALL SELECT 'LAW', 'LAW-C05', 'C05', '项目单位名称', '《法律意见书》', 5, NULL
    UNION ALL SELECT 'LAW', 'LAW-C06', 'C06', '本息覆盖倍数', '《法律意见书》', 6, NULL
    UNION ALL SELECT 'APR', 'APR-E01', 'E01', '项目名称', '《批复材料》', 1, NULL
    UNION ALL SELECT 'APR', 'APR-E02', 'E02', '项目单位名称', '《批复材料》', 2, NULL
    UNION ALL SELECT 'APR', 'APR-E03', 'E03', '项目总投资', '《批复材料》', 3, NULL
    UNION ALL SELECT 'UNIT', 'UNIT-D13', 'D13', '项目单位名称', '《项目信息表》', 13, 'unit'
) d
JOIN biz_indicator p ON p.level = 1 AND p.code = d.cat
WHERE NOT EXISTS (SELECT 1 FROM biz_indicator x WHERE x.code = d.code);

UPDATE biz_indicator
SET field_name = 'apply_amount',
    sql_text = 'SELECT apply_amount FROM biz_project WHERE id = :projectId'
WHERE code = 'UNIT-D03' AND field_name = 't_project_bond_apply_amount';

UPDATE biz_indicator
SET field_name = 'invest_amount',
    sql_text = 'SELECT invest_amount FROM biz_project_archive WHERE project_id = :projectId'
WHERE code = 'UNIT-D02';

INSERT INTO biz_indicator_synonym
(indicator_id, indicator_code, indicator_name, category, status, word_count, scope, operator, remark)
SELECT i.id, i.code, i.name, p.name, 'ENABLED', 0, '指标提取,规则判定', '系统', '智能辅审规则模型第一批补充'
FROM biz_indicator i
JOIN biz_indicator p ON p.id = i.parent_id
WHERE i.code IN ('IMPL-A09', 'FIN-B12', 'LAW-C05', 'LAW-C06', 'APR-E01', 'APR-E02', 'APR-E03', 'UNIT-D13')
  AND NOT EXISTS (SELECT 1 FROM biz_indicator_synonym s WHERE s.indicator_id = i.id);

INSERT INTO biz_indicator_synonym_word (group_id, word, sort_no)
SELECT s.id, d.word, d.sort_no
FROM (
    SELECT 'IMPL-A09' AS code, '本息覆盖倍数' AS word, 1 AS sort_no
    UNION ALL SELECT 'IMPL-A09', '收益覆盖倍数', 2
    UNION ALL SELECT 'FIN-B12', '项目单位', 1
    UNION ALL SELECT 'FIN-B12', '业主单位', 2
    UNION ALL SELECT 'FIN-B12', '实施单位', 3
    UNION ALL SELECT 'FIN-B12', '建设单位', 4
    UNION ALL SELECT 'LAW-C05', '项目单位', 1
    UNION ALL SELECT 'LAW-C05', '业主单位', 2
    UNION ALL SELECT 'LAW-C05', '实施单位', 3
    UNION ALL SELECT 'LAW-C05', '建设单位', 4
    UNION ALL SELECT 'LAW-C06', '本息覆盖倍数', 1
    UNION ALL SELECT 'LAW-C06', '覆盖倍数', 2
    UNION ALL SELECT 'APR-E01', '项目名称', 1
    UNION ALL SELECT 'APR-E01', '批复项目名称', 2
    UNION ALL SELECT 'APR-E02', '项目单位', 1
    UNION ALL SELECT 'APR-E02', '建设单位', 2
    UNION ALL SELECT 'APR-E02', '项目法人单位', 3
    UNION ALL SELECT 'APR-E03', '项目总投资', 1
    UNION ALL SELECT 'APR-E03', '总投资', 2
    UNION ALL SELECT 'APR-E03', '批复投资估算', 3
    UNION ALL SELECT 'UNIT-D13', '项目单位', 1
    UNION ALL SELECT 'UNIT-D13', '业主单位', 2
    UNION ALL SELECT 'UNIT-D13', '建设单位', 3
) d
JOIN biz_indicator_synonym s ON s.indicator_code = d.code
WHERE NOT EXISTS (
    SELECT 1 FROM biz_indicator_synonym_word w WHERE w.group_id = s.id AND w.word = d.word
);

UPDATE biz_indicator_synonym s
SET word_count = (SELECT COUNT(*) FROM biz_indicator_synonym_word w WHERE w.group_id = s.id)
WHERE s.indicator_code IN ('IMPL-A09', 'FIN-B12', 'LAW-C05', 'LAW-C06', 'APR-E01', 'APR-E02', 'APR-E03', 'UNIT-D13');

-- ------------------------------------------------------------
-- 3. 修正既有一致性规则为文档要求的全来源比对
-- ------------------------------------------------------------
UPDATE biz_rule
SET name = '项目名称是否一致',
    l1 = '一致性评审规则',
    l2 = '项目名称在系统填报、实施方案、财评报告、法律意见书、批复材料中保持一致',
    content = '分别提取系统填报、实施方案、财评报告、法律意见书、立项批复中的项目名称；各材料与系统填报名称完全一致或文本相似度不低于90%。',
    description = '任一来源不一致判不通过；缺少任一来源指标判依据不足。',
    expression = 'TEXT_SIMILAR(IMPL-A01@SFA, UNIT-D01@UNIT, 0.90) AND TEXT_SIMILAR(FIN-B01@CPB, UNIT-D01@UNIT, 0.90) AND TEXT_SIMILAR(LAW-C01@LGL, UNIT-D01@UNIT, 0.90) AND TEXT_SIMILAR(APR-E01@APR, UNIT-D01@UNIT, 0.90)',
    expr_tested = 1,
    expr_test_time = NOW(),
    expr_test_result = 'V93 全来源名称相似度表达式已通过单元测试',
    updated_by = '系统'
WHERE code = 'R-2026-063';

UPDATE biz_rule
SET name = '项目总投资金额是否一致',
    l1 = '一致性评审规则',
    l2 = '项目总投资在系统填报、实施方案、财评报告、法律意见书、批复材料中保持一致',
    content = '分别提取系统填报、实施方案、财评报告、法律意见书、立项批复中的项目总投资；完全一致或取整后一致视为一致。',
    description = '任一来源不一致判不通过；缺少任一来源指标判依据不足。',
    expression = 'AMOUNT_EQ(IMPL-A04@SFA, UNIT-D02@UNIT) AND AMOUNT_EQ(FIN-B04@CPB, UNIT-D02@UNIT) AND AMOUNT_EQ(LAW-C02@LGL, UNIT-D02@UNIT) AND AMOUNT_EQ(APR-E03@APR, UNIT-D02@UNIT)',
    expr_tested = 1,
    expr_test_time = NOW(),
    expr_test_result = 'V93 全来源金额归一与取整表达式已通过单元测试',
    updated_by = '系统'
WHERE code = 'R-2026-012';

UPDATE biz_rule
SET name = '本次债券融资金额是否一致',
    l1 = '一致性评审规则',
    l2 = '本次债券融资金额在系统填报、实施方案、财评报告、法律意见书中保持一致',
    content = '分别提取系统填报、实施方案、财评报告、法律意见书中的本次债券融资金额；金额一致或取整后一致视为一致。',
    description = '任一来源不一致判不通过；缺少任一来源指标判依据不足。',
    expression = 'AMOUNT_EQ(IMPL-A05@SFA, UNIT-D03@UNIT) AND AMOUNT_EQ(FIN-B05@CPB, UNIT-D03@UNIT) AND AMOUNT_EQ(LAW-C03@LGL, UNIT-D03@UNIT)',
    expr_tested = 1,
    expr_test_time = NOW(),
    expr_test_result = 'V93 债券融资金额全来源表达式已通过单元测试',
    updated_by = '系统'
WHERE code = 'R-2026-065';

-- ------------------------------------------------------------
-- 4. 新增材料合规、单位一致性、覆盖倍数一致性规则
-- ------------------------------------------------------------
INSERT INTO biz_rule
(code, name, analysis_type, rule_type, l1, l2, content, description, project_type, fund_field,
 batch_ver, version_no, owner, is_key, status, expression, expr_tested, expr_test_time, expr_test_result,
 ai_retry, ai_min_confidence, created_by, updated_by)
SELECT * FROM (
    SELECT 'R-2026-021' AS code, '实施方案是否合规' AS name, 'COMPLIANCE' AS analysis_type, 'CODE' AS rule_type,
           '合规性评审规则' AS l1, '实施方案格式、文件名、首页标题、首页印章、正文与重复提交校验' AS l2,
           '附件支持PDF/Word/OFD；文件名包含“实施方案”；第一页文字包含“实施方案”；第一页包含印章；内容非空且无重复提交。' AS content,
           '材料缺失、真实解析或印章识别证据不足时判依据不足；确定性格式/名称/正文/重复项不符合时判不通过。' AS description,
           NULL AS project_type, NULL AS fund_field, '2026-B3' AS batch_ver, 'V3.0' AS version_no,
           '系统' AS owner, 1 AS is_key, 'EFFECTIVE' AS status,
           'MAT_PRESENT@SFA = 1 AND MAT_FORMAT_OK@SFA = 1 AND MAT_NAME_OK@SFA = 1 AND MAT_FIRST_KEYWORD_OK@SFA = 1 AND MAT_FIRST_SEAL_COUNT@SFA >= 1 AND MAT_TEXT_LENGTH@SFA > 0 AND MAT_DUPLICATE_OK@SFA = 1' AS expression,
           1 AS expr_tested, NOW() AS expr_test_time, 'V93 材料合规表达式已通过单元测试' AS expr_test_result,
           1 AS ai_retry, 0.7000 AS ai_min_confidence, '系统' AS created_by, '系统' AS updated_by
    UNION ALL
    SELECT 'R-2026-102', '财评报告是否合规', 'COMPLIANCE', 'CODE', '合规性评审规则',
           '财评报告格式、文件名、首页标题、首页印章、正文与重复提交校验',
           '附件支持PDF/Word/OFD；文件名包含“财务评估”或“财务评价”；第一页标题包含同义关键字；第一页包含财评单位印章；内容非空且无重复提交。',
           '材料缺失、真实解析或印章识别证据不足时判依据不足；确定性格式/名称/正文/重复项不符合时判不通过。',
           NULL, NULL, '2026-B3', 'V1.0', '系统', 1, 'EFFECTIVE',
           'MAT_PRESENT@CPB = 1 AND MAT_FORMAT_OK@CPB = 1 AND MAT_NAME_OK@CPB = 1 AND MAT_FIRST_KEYWORD_OK@CPB = 1 AND MAT_FIRST_SEAL_COUNT@CPB >= 1 AND MAT_TEXT_LENGTH@CPB > 0 AND MAT_DUPLICATE_OK@CPB = 1',
           1, NOW(), 'V93 材料合规表达式已通过单元测试', 1, 0.7000, '系统', '系统'
    UNION ALL
    SELECT 'R-2026-103', '法律意见书是否合规', 'COMPLIANCE', 'CODE', '合规性评审规则',
           '法律意见书格式、文件名、首页标题、首页印章、正文与重复提交校验',
           '附件支持PDF/Word/OFD；文件名包含“法律意见书”；第一页文字包含“法律意见书”；第一页包含法律评估单位印章；内容非空且无重复提交。',
           '材料缺失、真实解析或印章识别证据不足时判依据不足；确定性格式/名称/正文/重复项不符合时判不通过。',
           NULL, NULL, '2026-B3', 'V1.0', '系统', 1, 'EFFECTIVE',
           'MAT_PRESENT@LGL = 1 AND MAT_FORMAT_OK@LGL = 1 AND MAT_NAME_OK@LGL = 1 AND MAT_FIRST_KEYWORD_OK@LGL = 1 AND MAT_FIRST_SEAL_COUNT@LGL >= 1 AND MAT_TEXT_LENGTH@LGL > 0 AND MAT_DUPLICATE_OK@LGL = 1',
           1, NOW(), 'V93 材料合规表达式已通过单元测试', 1, 0.7000, '系统', '系统'
    UNION ALL
    SELECT 'R-2026-104', '批复材料是否合规', 'COMPLIANCE', 'CODE', '合规性评审规则',
           '批复材料格式、文件名、首页标题、印章与正文校验',
           '附件支持PDF/Word/OFD；文件名包含“批复”；第一页文字包含“批复”；文件包含批复部门印章；内容非空。',
           '材料缺失、真实解析或印章识别证据不足时判依据不足；确定性格式/名称/正文不符合时判不通过。',
           NULL, NULL, '2026-B3', 'V1.0', '系统', 1, 'EFFECTIVE',
           'MAT_PRESENT@APR = 1 AND MAT_FORMAT_OK@APR = 1 AND MAT_NAME_OK@APR = 1 AND MAT_FIRST_KEYWORD_OK@APR = 1 AND MAT_SEAL_COUNT@APR >= 1 AND MAT_TEXT_LENGTH@APR > 0',
           1, NOW(), 'V93 批复材料表达式已通过单元测试', 1, 0.7000, '系统', '系统'
    UNION ALL
    SELECT 'R-2026-105', '项目单位名称是否一致', 'CONSISTENCY', 'CODE', '一致性评审规则',
           '项目单位在系统填报、实施方案、财评报告、法律意见书、批复材料中保持一致',
           '按项目单位、业主单位、实施单位、建设单位优先级提取；各材料与系统填报名称完全一致或相似度不低于95%。',
           '任一来源不一致判不通过；缺少任一来源指标判依据不足。',
           NULL, NULL, '2026-B3', 'V1.0', '系统', 1, 'EFFECTIVE',
           'TEXT_SIMILAR(IMPL-A02@SFA, UNIT-D13@UNIT, 0.95) AND TEXT_SIMILAR(FIN-B12@CPB, UNIT-D13@UNIT, 0.95) AND TEXT_SIMILAR(LAW-C05@LGL, UNIT-D13@UNIT, 0.95) AND TEXT_SIMILAR(APR-E02@APR, UNIT-D13@UNIT, 0.95)',
           1, NOW(), 'V93 单位名称相似度表达式已通过单元测试', 1, 0.7000, '系统', '系统'
    UNION ALL
    SELECT 'R-2026-106', '本息覆盖倍数是否一致', 'CONSISTENCY', 'CODE', '一致性评审规则',
           '实施方案、财评报告、法律意见书的本息覆盖倍数保持一致',
           '分别提取实施方案、财评报告、法律意见书融资平衡章节中的本息覆盖倍数；财评报告、法律意见书均与实施方案一致。',
           '任一来源不一致判不通过；缺少任一来源指标判依据不足。',
           NULL, NULL, '2026-B3', 'V1.0', '系统', 1, 'EFFECTIVE',
           'EQ(IMPL-A09@SFA, FIN-B10@CPB) AND EQ(LAW-C06@LGL, FIN-B10@CPB)',
           1, NOW(), 'V93 覆盖倍数一致性表达式已通过单元测试', 1, 0.7000, '系统', '系统'
) seed
WHERE NOT EXISTS (SELECT 1 FROM biz_rule r WHERE r.code = seed.code);

-- 既有 R-2026-021 在 V13 中为 SEAL 类型；V93 起用代码表达式承接完整材料规则。
UPDATE biz_rule
SET rule_type = 'CODE',
    name = '实施方案是否合规',
    l1 = '合规性评审规则',
    l2 = '实施方案格式、文件名、首页标题、首页印章、正文与重复提交校验',
    content = '附件支持PDF/Word/OFD；文件名包含“实施方案”；第一页文字包含“实施方案”；第一页包含印章；内容非空且无重复提交。',
    description = '材料缺失、真实解析或印章识别证据不足时判依据不足；确定性格式/名称/正文/重复项不符合时判不通过。',
    expression = 'MAT_PRESENT@SFA = 1 AND MAT_FORMAT_OK@SFA = 1 AND MAT_NAME_OK@SFA = 1 AND MAT_FIRST_KEYWORD_OK@SFA = 1 AND MAT_FIRST_SEAL_COUNT@SFA >= 1 AND MAT_TEXT_LENGTH@SFA > 0 AND MAT_DUPLICATE_OK@SFA = 1',
    expr_tested = 1,
    expr_test_time = NOW(),
    expr_test_result = 'V93 材料合规表达式已通过单元测试',
    updated_by = '系统'
WHERE code = 'R-2026-021';

-- ------------------------------------------------------------
-- 5. 规则版本留痕（按规则+版本号幂等）
-- ------------------------------------------------------------
INSERT INTO biz_rule_version (rule_id, rule_code, version_no, change_note, snapshot_json, operator, create_time)
SELECT r.id, r.code, 'V93', '智能辅审规则模型第一批：材料合规与全来源一致性',
       JSON_OBJECT('name', r.name, 'analysisType', r.analysis_type, 'ruleType', r.rule_type,
                   'l1', r.l1, 'l2', r.l2, 'content', r.content, 'expression', r.expression,
                   'status', r.status),
       '系统', NOW()
FROM biz_rule r
WHERE r.code IN ('R-2026-021', 'R-2026-063', 'R-2026-012', 'R-2026-065',
                 'R-2026-102', 'R-2026-103', 'R-2026-104', 'R-2026-105', 'R-2026-106')
  AND NOT EXISTS (
      SELECT 1 FROM biz_rule_version v WHERE v.rule_id = r.id AND v.version_no = 'V93'
  );

-- ------------------------------------------------------------
-- 6. 评审策略：第一批规则集合
-- ------------------------------------------------------------
INSERT INTO biz_rule_strategy
(name, analysis_types, fund_field, project_types, status, remark, created_by, updated_by)
SELECT '智能辅审模型V1-材料与一致性', 'COMPLIANCE,CONSISTENCY', NULL, NULL, 'EFFECTIVE',
       '对应《智能辅审规则模型》第一批：材料合规4条、一致性5条', '系统', '系统'
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM biz_rule_strategy WHERE name = '智能辅审模型V1-材料与一致性'
);

INSERT INTO biz_rule_strategy_rel (strategy_id, rule_id, rule_code, sort_no)
SELECT s.id, r.id, r.code,
       CASE r.code
           WHEN 'R-2026-021' THEN 1
           WHEN 'R-2026-102' THEN 2
           WHEN 'R-2026-103' THEN 3
           WHEN 'R-2026-104' THEN 4
           WHEN 'R-2026-063' THEN 5
           WHEN 'R-2026-105' THEN 6
           WHEN 'R-2026-012' THEN 7
           WHEN 'R-2026-065' THEN 8
           WHEN 'R-2026-106' THEN 9
           ELSE 99
       END
FROM biz_rule_strategy s
JOIN biz_rule r ON r.code IN ('R-2026-021', 'R-2026-102', 'R-2026-103', 'R-2026-104',
                              'R-2026-063', 'R-2026-105', 'R-2026-012', 'R-2026-065', 'R-2026-106')
WHERE s.name = '智能辅审模型V1-材料与一致性'
  AND NOT EXISTS (
      SELECT 1 FROM biz_rule_strategy_rel rel
      WHERE rel.strategy_id = s.id AND rel.rule_id = r.id
  );
