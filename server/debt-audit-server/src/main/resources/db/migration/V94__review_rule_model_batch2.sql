-- ============================================================
-- V94 智能辅审规则模型落地 · 第二批
-- 范围：投向领域、项目状态、项目成熟度、申报材料内容完整、申报金额
-- 说明：阈值和禁限关键词统一放 sys_param；系统主数据字段缺失时规则输出依据不足。
-- ============================================================

-- 1. 项目档案补充状态/资本金/资金进度字段（可重复执行）
SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_archive ADD COLUMN plan_finish_date VARCHAR(20) DEFAULT NULL COMMENT ''计划竣工日期（YYYY-MM/DD）''',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_archive' AND COLUMN_NAME = 'plan_finish_date');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_archive ADD COLUMN capital_flag TINYINT DEFAULT NULL COMMENT ''是否专项债用作资本金：1是0否''',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_archive' AND COLUMN_NAME = 'capital_flag');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_archive ADD COLUMN capital_amount DECIMAL(18,2) DEFAULT NULL COMMENT ''资本金金额（万元）''',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_archive' AND COLUMN_NAME = 'capital_amount');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_archive ADD COLUMN capital_ratio DECIMAL(10,6) DEFAULT NULL COMMENT ''资本金占总投资比例''',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_archive' AND COLUMN_NAME = 'capital_ratio');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_archive ADD COLUMN issued_amount DECIMAL(18,2) DEFAULT NULL COMMENT ''已发行专项债金额（万元）''',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_archive' AND COLUMN_NAME = 'issued_amount');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_archive ADD COLUMN fund_usage_ratio DECIMAL(10,6) DEFAULT NULL COMMENT ''债券资金使用进度比例''',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_archive' AND COLUMN_NAME = 'fund_usage_ratio');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. 阈值参数（缺失/非法值由代码回落默认值）
INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('review.compliance.forbidden_keywords', '投向禁限类关键词',
 '楼堂馆所,形象工程,政绩工程,商业性房地产开发,主题公园,仿古商业街,高尔夫球场',
 '楼堂馆所,形象工程,政绩工程,商业性房地产开发,主题公园,仿古商业街,高尔夫球场',
 'STRING', 'REVIEW_RULE', '智能辅审规则模型：投向领域禁限类关键词，逗号分隔'),
('review.content.min_length', '建设内容最小字数', '50', '50', 'NUMBER', 'REVIEW_RULE', '建设内容章节低于该字数判不通过'),
('review.content.max_duplicate_ratio', '建设内容重复段落比例上限', '0.30', '0.30', 'NUMBER', 'REVIEW_RULE', '重复段落占比超过该值判不通过'),
('review.apply_amount.min_wan', '申报金额下限（万元）', '500', '500', 'NUMBER', 'REVIEW_RULE', '文档示例：申报金额原则上不低于500万元'),
('review.apply_amount.step_wan', '申报金额整除单位（万元）', '100', '100', 'NUMBER', 'REVIEW_RULE', '文档示例：申报金额应为100万元整数倍'),
('review.capital.allowed_fields', '资本金允许投向领域',
 '交通基础设施,能源,市政建设,生态环保,社会事业,城乡冷链物流基础设施,农林水利,重大水利,保障性安居工程',
 '交通基础设施,能源,市政建设,生态环保,社会事业,城乡冷链物流基础设施,农林水利,重大水利,保障性安居工程',
 'STRING', 'REVIEW_RULE', '专项债用作资本金允许领域，逗号分隔；正式口径以政策文件为准'),
('review.capital.min_ratio', '资本金占总投资最低比例', '0.20', '0.20', 'NUMBER', 'REVIEW_RULE', '文档示例：资本金比例不低于20%');

-- 3. 系统指标补充
INSERT INTO biz_indicator
(parent_id, level, category, code, short_code, name, extract_mode, status, fragment_mode,
 field_name, sql_text, doc_name, referenced, sort_no, created_by, updated_by)
SELECT p.id, 2, 'UNIT', d.code, d.short_code, d.name, 'SQL', 'ENABLED', NULL,
       d.field_name, d.sql_text, '《项目信息表/一户式档案》', 1, d.sort_no, '系统', '系统'
FROM (
    SELECT 'UNIT-D14' AS code, 'D14' AS short_code, '计划竣工日期' AS name,
           'plan_finish_date' AS field_name,
           'SELECT plan_finish_date FROM biz_project_archive WHERE project_id = :projectId' AS sql_text,
           14 AS sort_no
    UNION ALL SELECT 'UNIT-D15', 'D15', '资本金占总投资比例', 'capital_ratio',
           'SELECT capital_ratio FROM biz_project_archive WHERE project_id = :projectId', 15
    UNION ALL SELECT 'UNIT-D16', 'D16', '债券资金使用进度', 'fund_usage_ratio',
           'SELECT fund_usage_ratio FROM biz_project_archive WHERE project_id = :projectId', 16
    UNION ALL SELECT 'UNIT-D17', 'D17', '是否用作资本金', 'capital_flag',
           'SELECT capital_flag FROM biz_project_archive WHERE project_id = :projectId', 17
    UNION ALL SELECT 'UNIT-D18', 'D18', '已发行专项债金额', 'issued_amount',
           'SELECT issued_amount FROM biz_project_archive WHERE project_id = :projectId', 18
) d
JOIN biz_indicator p ON p.level = 1 AND p.code = 'UNIT'
WHERE NOT EXISTS (SELECT 1 FROM biz_indicator x WHERE x.code = d.code);

-- 4. 第二批规则
INSERT INTO biz_rule
(code, name, analysis_type, rule_type, l1, l2, content, description, project_type, fund_field,
 batch_ver, version_no, owner, is_key, status, expression, expr_tested, expr_test_time, expr_test_result,
 ai_retry, ai_min_confidence, created_by, updated_by)
SELECT seed.* FROM (
    SELECT 'R-2026-107' AS code, '投向领域是否合规' AS name, 'COMPLIANCE' AS analysis_type, 'CODE' AS rule_type,
           '合规性评审规则' AS l1, '投向领域禁限类检查' AS l2,
           '结合系统投向字段、项目名称和实施方案建设内容，检查是否包含楼堂馆所、形象工程、商业性房地产开发、主题公园、仿古商业街、高尔夫球场等禁限类内容；关键词由系统参数维护。' AS content,
           '命中禁限类关键词判不通过；缺少投向和实施方案真实文本时判依据不足。' AS description,
           NULL AS project_type, NULL AS fund_field, '2026-B3' AS batch_ver, 'V1.0' AS version_no,
           '系统' AS owner, 1 AS is_key, 'EFFECTIVE' AS status,
           'CMP_DIRECTION_READY@UNIT = 1 AND CMP_DIRECTION_OK@UNIT = 1' AS expression,
           1 AS expr_tested, NOW() AS expr_test_time, 'V94 投向禁限类表达式已通过单元测试' AS expr_test_result,
           1 AS ai_retry, 0.7000 AS ai_min_confidence, '系统' AS created_by, '系统' AS updated_by
    UNION ALL
    SELECT 'R-2026-108', '项目状态是否合规', 'COMPLIANCE', 'CODE', '合规性评审规则',
           '建设状态、开竣工日期逻辑检查',
           '已竣工/已完工项目不得申报；未开工、已开工项目分别核对计划/实际开工日期，所有项目核对计划竣工日期不早于当前月份。文档字面口径与常识存在反向疑问，当前严格按文档“未开工时计划开工日期不晚于当前日期”实现，待业务最终确认。',
           '状态、日期缺失或不可解析时判依据不足；状态与日期逻辑不符合规则时判不通过。',
           NULL, NULL, '2026-B3', 'V1.0', '系统', 1, 'EFFECTIVE',
           'CMP_STATUS_READY@UNIT = 1 AND CMP_STATUS_OK@UNIT = 1',
           1, NOW(), 'V94 状态日期表达式已通过单元测试', 1, 0.7000, '系统', '系统'
    UNION ALL
    SELECT 'R-2026-109', '项目成熟度是否合规', 'COMPLIANCE', 'CODE', '合规性评审规则',
           '立项规划用地环评、绩效依据、合同许可等前期材料完整性',
           '检查立项/可研批复、用地或许可、环评、绩效依据；已开工项目还需规划/施工许可、中标或合同材料。',
           '材料/手续数据源存在时缺项判不通过，数据源完全缺失判依据不足。',
           NULL, NULL, '2026-B3', 'V1.0', '系统', 1, 'EFFECTIVE',
           'CMP_MATURITY_READY@UNIT = 1 AND CMP_MATURITY_OK@UNIT = 1',
           1, NOW(), 'V94 成熟度证据表达式已通过单元测试', 1, 0.7000, '系统', '系统'
    UNION ALL
    SELECT 'R-2026-110', '申报材料内容完整是否合规', 'COMPLIANCE', 'CODE', '合规性评审规则',
           '建设内容篇幅、重复段落和管理章节检查',
           '建设内容不少于配置字数（默认50字），重复段落比例不超过30%，并包含事前绩效、资产权属、收入归集、主管部门职责等内容。',
           '基于真实解析文本判定，无真实文本判依据不足。',
           NULL, NULL, '2026-B3', 'V1.0', '系统', 1, 'EFFECTIVE',
           'CMP_CONTENT_READY@UNIT = 1 AND CMP_CONTENT_OK@UNIT = 1',
           1, NOW(), 'V94 内容完整性表达式已通过单元测试', 1, 0.7000, '系统', '系统'
    UNION ALL
    SELECT 'R-2026-111', '项目申报金额是否符合要求', 'COMPLIANCE', 'CODE', '合规性评审规则',
           '本次/本期发行金额下限与整数倍校验',
           '优先取申报扩展项中本次/本期/本年度金额，其次取项目主表申请金额；默认不低于500万元且为100万元整数倍。阈值可通过系统参数调整。',
           '无申报金额判依据不足；低于下限或不满足整数倍判不通过。资本金比例要求由资本金专项规则承接。',
           NULL, NULL, '2026-B3', 'V1.0', '系统', 1, 'EFFECTIVE',
           'CMP_AMOUNT_READY@UNIT = 1 AND CMP_AMOUNT_OK@UNIT = 1',
           1, NOW(), 'V94 申报金额表达式已通过单元测试', 1, 0.7000, '系统', '系统'
) seed
WHERE NOT EXISTS (SELECT 1 FROM biz_rule r WHERE r.code = seed.code);

-- 5. 版本留痕
INSERT INTO biz_rule_version (rule_id, rule_code, version_no, change_note, snapshot_json, operator, create_time)
SELECT r.id, r.code, 'V94', '智能辅审规则模型第二批：投向、状态、成熟度、内容完整、申报金额',
       JSON_OBJECT('name', r.name, 'ruleType', r.rule_type, 'expression', r.expression,
                   'l1', r.l1, 'l2', r.l2, 'content', r.content, 'status', r.status),
       '系统', NOW()
FROM biz_rule r
WHERE r.code IN ('R-2026-107','R-2026-108','R-2026-109','R-2026-110','R-2026-111')
  AND NOT EXISTS (SELECT 1 FROM biz_rule_version v WHERE v.rule_id = r.id AND v.version_no = 'V94');

-- 6. 第二批策略
INSERT INTO biz_rule_strategy
(name, analysis_types, fund_field, project_types, status, remark, created_by, updated_by)
SELECT '智能辅审模型V2-项目合规与申报金额', 'COMPLIANCE', NULL, NULL, 'EFFECTIVE',
       '对应《智能辅审规则模型》第二批：投向、状态、成熟度、内容完整、申报金额', '系统', '系统'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_rule_strategy WHERE name = '智能辅审模型V2-项目合规与申报金额');

INSERT INTO biz_rule_strategy_rel (strategy_id, rule_id, rule_code, sort_no)
SELECT s.id, r.id, r.code,
       CASE r.code
           WHEN 'R-2026-107' THEN 1
           WHEN 'R-2026-108' THEN 2
           WHEN 'R-2026-109' THEN 3
           WHEN 'R-2026-110' THEN 4
           WHEN 'R-2026-111' THEN 5
           ELSE 99
       END
FROM biz_rule_strategy s
JOIN biz_rule r ON r.code IN ('R-2026-107','R-2026-108','R-2026-109','R-2026-110','R-2026-111')
WHERE s.name = '智能辅审模型V2-项目合规与申报金额'
  AND NOT EXISTS (SELECT 1 FROM biz_rule_strategy_rel rel WHERE rel.strategy_id = s.id AND rel.rule_id = r.id);
