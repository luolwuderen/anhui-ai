-- ============================================================
-- V108：规则“分析类型”调整为七类
-- 完整性、必要性、可行性、成熟度、经济性、合理性、合规性
--
-- 说明：
-- 1. 不新增“评审维度”字段，直接收敛既有 biz_rule.analysis_type 与 rule_analysis_type 字典。
-- 2. 下列映射沿用已确认口径：一致性规则归入合理性；材料形式审查归入合规性；
--    R-2026-108/018/115/066 归可行性；R-2026-109 归成熟度；R-2026-110 归完整性；
--    R-2026-113 归经济性；R-2026-111/112 归合规性。
-- 3. 用户后续自建规则若仍是旧 CONSISTENCY，统一平滑迁移到 RATIONALITY。
-- 4. 策略的 analysis_types 按实际关联规则重新聚合；未关联规则的策略只做旧值替换。
-- 可重复执行。
-- ============================================================

DROP TEMPORARY TABLE IF EXISTS tmp_analysis_type_map;
CREATE TEMPORARY TABLE tmp_analysis_type_map (
    rule_code VARCHAR(40) NOT NULL PRIMARY KEY,
    target_type VARCHAR(20) NOT NULL
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO tmp_analysis_type_map (rule_code, target_type) VALUES
-- 完整性
('R-2026-110', 'COMPLETENESS'),
-- 可行性
('R-2026-018', 'FEASIBILITY'),
('R-2026-066', 'FEASIBILITY'),
('R-2026-108', 'FEASIBILITY'),
('R-2026-115', 'FEASIBILITY'),
-- 成熟度
('R-2026-109', 'MATURITY'),
-- 经济性
('R-2026-113', 'ECONOMY'),
-- 合理性：跨文档一致性 11 条
('R-2026-012', 'RATIONALITY'),
('R-2026-061', 'RATIONALITY'),
('R-2026-062', 'RATIONALITY'),
('R-2026-063', 'RATIONALITY'),
('R-2026-064', 'RATIONALITY'),
('R-2026-065', 'RATIONALITY'),
('R-2026-067', 'RATIONALITY'),
('R-2026-068', 'RATIONALITY'),
('R-2026-069', 'RATIONALITY'),
('R-2026-105', 'RATIONALITY'),
('R-2026-106', 'RATIONALITY'),
-- 合理性：收支预算与 23 类收入、3 条收入前置要求
('R-2026-114', 'RATIONALITY'),
('R-2026-201', 'RATIONALITY'),
('R-2026-202', 'RATIONALITY'),
('R-2026-203', 'RATIONALITY'),
('R-2026-204', 'RATIONALITY'),
('R-2026-205', 'RATIONALITY'),
('R-2026-206', 'RATIONALITY'),
('R-2026-207', 'RATIONALITY'),
('R-2026-208', 'RATIONALITY'),
('R-2026-209', 'RATIONALITY'),
('R-2026-210', 'RATIONALITY'),
('R-2026-211', 'RATIONALITY'),
('R-2026-212', 'RATIONALITY'),
('R-2026-213', 'RATIONALITY'),
('R-2026-214', 'RATIONALITY'),
('R-2026-215', 'RATIONALITY'),
('R-2026-216', 'RATIONALITY'),
('R-2026-217', 'RATIONALITY'),
('R-2026-218', 'RATIONALITY'),
('R-2026-219', 'RATIONALITY'),
('R-2026-220', 'RATIONALITY'),
('R-2026-221', 'RATIONALITY'),
('R-2026-222', 'RATIONALITY'),
('R-2026-223', 'RATIONALITY'),
('R-2026-224', 'RATIONALITY'),
('R-2026-225', 'RATIONALITY'),
('R-2026-227', 'RATIONALITY'),
-- 合规性：材料形式、投向、申报金额/资本金、特别收入批复
('R-2025-033', 'COMPLIANCE'),
('R-2026-021', 'COMPLIANCE'),
('R-2026-025', 'COMPLIANCE'),
('R-2026-070', 'COMPLIANCE'),
('R-2026-102', 'COMPLIANCE'),
('R-2026-103', 'COMPLIANCE'),
('R-2026-104', 'COMPLIANCE'),
('R-2026-107', 'COMPLIANCE'),
('R-2026-111', 'COMPLIANCE'),
('R-2026-112', 'COMPLIANCE'),
('R-2026-226', 'COMPLIANCE');

DROP TEMPORARY TABLE IF EXISTS tmp_analysis_type_change;
CREATE TEMPORARY TABLE tmp_analysis_type_change AS
SELECT r.id AS rule_id,
       r.code AS rule_code,
       r.analysis_type AS old_type,
       COALESCE(
           m.target_type,
           CASE r.analysis_type
               WHEN 'CONSISTENCY' THEN 'RATIONALITY'
               ELSE r.analysis_type
           END
       ) AS new_type
FROM biz_rule r
LEFT JOIN tmp_analysis_type_map m ON m.rule_code = r.code;

UPDATE biz_rule r
JOIN tmp_analysis_type_change c ON c.rule_id = r.id
SET r.analysis_type = c.new_type,
    r.updated_by = '系统'
WHERE c.old_type <> c.new_type;

ALTER TABLE biz_rule
    MODIFY COLUMN analysis_type VARCHAR(20) NOT NULL DEFAULT 'COMPLETENESS'
    COMMENT '分析类型：COMPLETENESS/NECESSITY/FEASIBILITY/MATURITY/ECONOMY/RATIONALITY/COMPLIANCE';

-- 字典严格收敛为七项；按租户补齐，避免重复插入。
-- CONSISTENCY 是旧分析类型，分类编码中的 CONSISTENCY 分类不受影响。
DROP TEMPORARY TABLE IF EXISTS tmp_analysis_dict_seed;
CREATE TEMPORARY TABLE tmp_analysis_dict_seed (
    code VARCHAR(50) NOT NULL PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    sort_no INT NOT NULL
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO tmp_analysis_dict_seed (code, name, sort_no) VALUES
('COMPLETENESS', '完整性', 10),
('NECESSITY', '必要性', 20),
('FEASIBILITY', '可行性', 30),
('MATURITY', '成熟度', 40),
('ECONOMY', '经济性', 50),
('RATIONALITY', '合理性', 60),
('COMPLIANCE', '合规性', 70);

UPDATE sys_dict_item d
JOIN tmp_analysis_dict_seed seed ON seed.code = d.code
SET d.name = seed.name,
    d.sort = seed.sort_no,
    d.status = 1,
    d.remark = '规则模型七类分析类型'
WHERE d.type_code = 'rule_analysis_type';

INSERT INTO sys_dict_item (tenant_id, type_code, code, name, sort, status, remark)
SELECT dt.tenant_id, 'rule_analysis_type', seed.code, seed.name, seed.sort_no, 1, '规则模型七类分析类型'
FROM (
    SELECT DISTINCT tenant_id
    FROM sys_dict_type
    WHERE code = 'rule_analysis_type'
) dt
CROSS JOIN tmp_analysis_dict_seed seed
WHERE NOT EXISTS (
    SELECT 1
    FROM sys_dict_item d
    WHERE d.tenant_id = dt.tenant_id
      AND d.type_code = 'rule_analysis_type'
      AND d.code = seed.code
);

DELETE FROM sys_dict_item
WHERE type_code = 'rule_analysis_type'
  AND code = 'CONSISTENCY';

DROP TEMPORARY TABLE IF EXISTS tmp_analysis_dict_seed;

-- 策略分析类型按实际关联规则重新聚合，顺序与字典排序一致。
DROP TEMPORARY TABLE IF EXISTS tmp_strategy_analysis_types;
CREATE TEMPORARY TABLE tmp_strategy_analysis_types AS
SELECT rel.strategy_id AS strategy_id,
       GROUP_CONCAT(
           DISTINCT r.analysis_type
           ORDER BY FIELD(r.analysis_type,
               'COMPLETENESS', 'NECESSITY', 'FEASIBILITY', 'MATURITY',
               'ECONOMY', 'RATIONALITY', 'COMPLIANCE')
           SEPARATOR ','
       ) AS analysis_types
FROM biz_rule_strategy_rel rel
JOIN biz_rule r ON r.id = rel.rule_id
GROUP BY rel.strategy_id;

UPDATE biz_rule_strategy s
JOIN tmp_strategy_analysis_types t ON t.strategy_id = s.id
SET s.analysis_types = t.analysis_types;

-- 无关联规则的旧策略保留其业务意图，仅迁移废弃编码。
UPDATE biz_rule_strategy
SET analysis_types = REPLACE(analysis_types, 'CONSISTENCY', 'RATIONALITY')
WHERE FIND_IN_SET('CONSISTENCY', analysis_types) > 0;

-- “建设状态与开工日期逻辑”策略对应 R-2026-108，按七类口径归可行性。
UPDATE biz_rule_strategy s
SET s.analysis_types = 'FEASIBILITY'
WHERE s.name = '建设状态与开工日期逻辑'
  AND NOT EXISTS (
      SELECT 1 FROM biz_rule_strategy_rel rel WHERE rel.strategy_id = s.id
  );

-- 版本留痕：仅记录实际发生类型变化的规则。
INSERT INTO biz_rule_version (rule_id, rule_code, version_no, change_note, snapshot_json, operator, create_time)
SELECT r.id, r.code, 'V108',
       CONCAT('分析类型由「', c.old_type, '」调整为「', c.new_type, '」'),
       JSON_OBJECT('name', r.name, 'analysisType', r.analysis_type,
                   'categoryId', r.category_id, 'expression', r.expression,
                   'description', r.description, 'content', r.content, 'status', r.status),
       '系统', NOW()
FROM tmp_analysis_type_change c
JOIN biz_rule r ON r.id = c.rule_id
WHERE c.old_type <> c.new_type
  AND NOT EXISTS (
      SELECT 1 FROM biz_rule_version v
      WHERE v.rule_id = r.id AND v.version_no = 'V108'
  );

DROP TEMPORARY TABLE IF EXISTS tmp_strategy_analysis_types;
DROP TEMPORARY TABLE IF EXISTS tmp_analysis_type_change;
DROP TEMPORARY TABLE IF EXISTS tmp_analysis_type_map;
