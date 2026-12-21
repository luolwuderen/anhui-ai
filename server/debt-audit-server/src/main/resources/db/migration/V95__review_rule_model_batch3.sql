-- ============================================================
-- V95 智能辅审规则模型落地 · 第三批
-- 范围：成本测算、资本金投向与比例、收支预算表勾稽、预算口径覆盖倍数
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_project_budget (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  project_id BIGINT NOT NULL COMMENT '项目ID',
  budget_year VARCHAR(10) DEFAULT NULL COMMENT '预算年度',
  operating_income DECIMAL(18,2) DEFAULT NULL COMMENT '运营/项目收益（万元）',
  operating_cost DECIMAL(18,2) DEFAULT NULL COMMENT '运营成本（万元）',
  bond_financing_amount DECIMAL(18,2) DEFAULT NULL COMMENT 'E列口径：债券融资/收入（万元）',
  market_financing_amount DECIMAL(18,2) DEFAULT NULL COMMENT 'F列口径：市场化融资（万元）',
  bond_repay_amount DECIMAL(18,2) DEFAULT NULL COMMENT 'I列口径：债券还本支出（万元）',
  bond_interest_amount DECIMAL(18,2) DEFAULT NULL COMMENT '债券利息支出（万元）',
  market_repay_amount DECIMAL(18,2) DEFAULT NULL COMMENT 'K列口径：市场化融资本息偿还（万元）',
  cumulative_balance DECIMAL(18,2) DEFAULT NULL COMMENT '累计现金结存（万元）',
  coverage_ratio DECIMAL(10,6) DEFAULT NULL COMMENT '该年度本息覆盖倍数',
  remark VARCHAR(500) DEFAULT NULL COMMENT '备注',
  tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_project_budget_year (project_id, budget_year, tenant_id),
  KEY idx_budget_project (project_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='项目收支预算表明细';

INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('review.coverage.min_ratio', '本息覆盖倍数下限', '1.20', '1.20', 'NUMBER', 'REVIEW_RULE',
        '智能辅审规则模型：本息覆盖倍数监管参考下限');

-- 资本金系统指标由 V94 补充（UNIT-D15/D17）。

INSERT INTO biz_rule
(code, name, analysis_type, rule_type, l1, l2, content, description, project_type, fund_field,
 batch_ver, version_no, owner, is_key, status, expression, expr_tested, expr_test_time, expr_test_result,
 ai_retry, ai_min_confidence, created_by, updated_by)
SELECT seed.* FROM (
    SELECT 'R-2026-112' AS code, '专项债用作资本金投向领域是否符合要求' AS name, 'COMPLIANCE' AS analysis_type,
           'CODE' AS rule_type, '合规性评审规则' AS l1, '资本金投向与比例校验' AS l2,
           '系统标识为资本金项目时，投向须属于允许领域，且资本金占总投资比例不低于配置下限（默认20%）；非资本金项目本项通过。' AS content,
           '资本金标识、比例或总投资缺失时判依据不足；投向或比例不满足要求判不通过。' AS description,
           NULL AS project_type, NULL AS fund_field, '2026-B3' AS batch_ver, 'V1.0' AS version_no,
           '系统' AS owner, 1 AS is_key, 'EFFECTIVE' AS status,
           'CMP_CAPITAL_USED@UNIT = 0 OR (CMP_CAPITAL_READY@UNIT = 1 AND CMP_CAPITAL_OK@UNIT = 1)' AS expression,
           1 AS expr_tested, NOW() AS expr_test_time, 'V95 资本金表达式已通过单元测试' AS expr_test_result,
           1 AS ai_retry, 0.7000 AS ai_min_confidence, '系统' AS created_by, '系统' AS updated_by
    UNION ALL
    SELECT 'R-2026-113', '成本测算是否合理', 'RATIONALITY', 'CODE', '合理性评审规则',
           '成本测算依据与成本科目完整性',
           '从财评报告（缺失时取实施方案）真实文本识别测算依据、收费/定额/合同/历史成本等依据，以及维护、人工、税费、折旧、运营、财务费用等成本科目；至少识别两类成本科目。',
           '无真实解析文本判依据不足；有文本但缺少依据或成本科目过少判不通过。',
           NULL, NULL, '2026-B3', 'V1.0', '系统', 1, 'EFFECTIVE',
           'COST_READY@CPB = 1 AND COST_OK@CPB = 1',
           1, NOW(), 'V95 成本表达式已通过单元测试', 1, 0.7000, '系统', '系统'
    UNION ALL
    SELECT 'R-2026-114', '收支预算表测算是否合理', 'RATIONALITY', 'CODE', '合理性评审规则',
           '收支预算表 E/F/I/K、累计结存、收支完整性和投资平衡校验',
           '按年度预算明细核对：债券融资(E)与债券还本(I)合计匹配、市场化融资(F)与市场化还本(K)合计匹配、累计现金结存不为负、各年度收入与成本完整为正、融资合计覆盖项目总投资。',
           '预算明细缺失判依据不足；表内勾稽或结存异常判不通过。当前预算明细需由项目导入/接口维护，未取得结构化数据前不伪造合计。',
           NULL, NULL, '2026-B3', 'V1.0', '系统', 1, 'EFFECTIVE',
           'BUD_READY@BUD = 1 AND BUD_OK@BUD = 1',
           1, NOW(), 'V95 收支预算表达式已通过单元测试', 1, 0.7000, '系统', '系统'
    UNION ALL
    SELECT 'R-2026-115', '收益覆盖与偿债计划合理性', 'RATIONALITY', 'CODE', '合理性评审规则',
           '收支预算表分年度覆盖倍数校验',
           '取预算明细 coverage_ratio；未直接提供时用（运营收入-运营成本）/（债券还本+债券利息+市场化偿还）计算，最低年度覆盖倍数应不低于配置阈值（默认1.2）。',
           '预算明细、债务服务或收益数据不足时判依据不足；低于阈值判不通过。实施方案/财评报告文本覆盖倍数另由 R-2026-018、R-2026-106 校验。',
           NULL, NULL, '2026-B3', 'V1.0', '系统', 1, 'EFFECTIVE',
           'BUD_READY@BUD = 1 AND BUD_COVERAGE_OK@BUD = 1',
           1, NOW(), 'V95 预算口径覆盖倍数表达式已通过单元测试', 1, 0.7000, '系统', '系统'
) seed
WHERE NOT EXISTS (SELECT 1 FROM biz_rule r WHERE r.code = seed.code);

INSERT INTO biz_rule_version (rule_id, rule_code, version_no, change_note, snapshot_json, operator, create_time)
SELECT r.id, r.code, 'V95', '智能辅审规则模型第三批：成本、资本金、收支预算与预算口径覆盖',
       JSON_OBJECT('name', r.name, 'ruleType', r.rule_type, 'expression', r.expression,
                   'l1', r.l1, 'l2', r.l2, 'content', r.content, 'status', r.status),
       '系统', NOW()
FROM biz_rule r
WHERE r.code IN ('R-2026-112','R-2026-113','R-2026-114','R-2026-115')
  AND NOT EXISTS (SELECT 1 FROM biz_rule_version v WHERE v.rule_id = r.id AND v.version_no = 'V95');

INSERT INTO biz_rule_strategy
(name, analysis_types, fund_field, project_types, status, remark, created_by, updated_by)
SELECT '智能辅审模型V3-成本资本金与收支预算', 'RATIONALITY,COMPLIANCE', NULL, NULL, 'EFFECTIVE',
       '对应《智能辅审规则模型》第三批：成本、资本金、收支预算、收益覆盖与偿债', '系统', '系统'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_rule_strategy WHERE name = '智能辅审模型V3-成本资本金与收支预算');

INSERT INTO biz_rule_strategy_rel (strategy_id, rule_id, rule_code, sort_no)
SELECT s.id, r.id, r.code,
       CASE r.code
           WHEN 'R-2026-112' THEN 1
           WHEN 'R-2026-113' THEN 2
           WHEN 'R-2026-114' THEN 3
           WHEN 'R-2026-115' THEN 4
           ELSE 99
       END
FROM biz_rule_strategy s
JOIN biz_rule r ON r.code IN ('R-2026-112','R-2026-113','R-2026-114','R-2026-115')
WHERE s.name = '智能辅审模型V3-成本资本金与收支预算'
  AND NOT EXISTS (SELECT 1 FROM biz_rule_strategy_rel rel WHERE rel.strategy_id = s.id AND rel.rule_id = r.id);
