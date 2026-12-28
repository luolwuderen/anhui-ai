-- ============================================================
-- V106：规则评审分类严格对齐《智能辅审规则模型》
-- V105 已在本地/测试环境执行，因此本版本以前向修正方式收敛：
-- 1. 分类只保留文档明确的章节，不再为每条规则创建同名分类文件夹；
-- 2. 规则直接挂在对应章节分类下；
-- 3. 移除规则模型未定义的 review_dimension 字段、字典及 built_in 标记。
-- 可重复执行。
-- ============================================================

-- 规则模型只有合规性、一致性、合理性三个评审分类，未定义七维字段。
SET @ddl := (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE biz_rule DROP COLUMN review_dimension',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule' AND COLUMN_NAME = 'review_dimension');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

DELETE FROM sys_dict_item
WHERE type_code = 'rule_review_dimension'
  AND code IN ('COMPLETENESS','NECESSITY','FEASIBILITY','MATURITY','ECONOMY','RATIONALITY','COMPLIANCE');
DELETE FROM sys_dict_type WHERE code = 'rule_review_dimension';

-- ------------------------------------------------------------
-- 文档目录分类（标题后直接跟规则表的条目按“规则”处理，不建分类）
-- ------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp_rule_category_model;
CREATE TEMPORARY TABLE tmp_rule_category_model (
    lvl INT NOT NULL,
    code VARCHAR(64) NOT NULL PRIMARY KEY,
    parent_code VARCHAR(64) NULL,
    name VARCHAR(100) NOT NULL,
    sort_no INT NOT NULL
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO tmp_rule_category_model (lvl, code, parent_code, name, sort_no) VALUES
(1, 'COMPLIANCE', NULL, '合规性评审规则', 10),
(1, 'CONSISTENCY', NULL, '一致性评审规则', 20),
(1, 'RATIONALITY', NULL, '合理性评审规则', 30),

(2, 'RAT_REVENUE', 'RATIONALITY', '收入合理性评审规则', 10),
(2, 'RAT_COST', 'RATIONALITY', '成本合理性评审规则', 20),
(2, 'RAT_FUND_PLAN', 'RATIONALITY', '资金构成与使用计划合理性评审规则', 30),
(2, 'RAT_DEBT_COVERAGE', 'RATIONALITY', '收益覆盖与偿债计划合理性', 40),

(3, 'REV_PRECONDITION', 'RAT_REVENUE', '前置性评审规则', 5),
(3, 'REV_TRANSPORT', 'RAT_REVENUE', '交通类主营收入', 10),
(3, 'REV_EDUCATION', 'RAT_REVENUE', '教育类主营收入', 20),
(3, 'REV_HEALTH', 'RAT_REVENUE', '医疗卫生类主营收入', 30),
(3, 'REV_INDUSTRIAL', 'RAT_REVENUE', '产业园区主营收入', 40),
(3, 'REV_GENERAL', 'RAT_REVENUE', '通用类收入', 50),

(4, 'REV_HIGHWAY', 'REV_TRANSPORT', '高速公路主营收入', 10),
(4, 'REV_RAILWAY', 'REV_TRANSPORT', '轨道交通主营收入', 20),
(4, 'REV_URBAN_RAIL', 'REV_TRANSPORT', '城市轨道交通主营收入', 30),
(4, 'REV_KINDERGARTEN', 'REV_EDUCATION', '幼儿园主营收入', 10),
(4, 'REV_VOCATIONAL', 'REV_EDUCATION', '职业院校主营收入', 20),
(4, 'REV_HOSPITAL', 'REV_HEALTH', '医院主营收入', 10);

-- 补齐新增的“前置性评审规则”等缺失节点（按层级插入）。
INSERT INTO biz_rule_category
    (tenant_id, parent_id, category_code, category_name, sort_no, created_by, updated_by)
SELECT t.id, 0, s.code, s.name, s.sort_no, '系统', '系统'
FROM sys_tenant t
CROSS JOIN tmp_rule_category_model s
WHERE s.lvl = 1
  AND NOT EXISTS (SELECT 1 FROM biz_rule_category c
                  WHERE c.tenant_id = t.id AND c.category_code = s.code);

INSERT INTO biz_rule_category
    (tenant_id, parent_id, category_code, category_name, sort_no, created_by, updated_by)
SELECT t.id, p.id, s.code, s.name, s.sort_no, '系统', '系统'
FROM sys_tenant t
CROSS JOIN tmp_rule_category_model s
JOIN biz_rule_category p ON p.tenant_id = t.id AND p.category_code = s.parent_code
WHERE s.lvl = 2
  AND NOT EXISTS (SELECT 1 FROM biz_rule_category c
                  WHERE c.tenant_id = t.id AND c.category_code = s.code);

INSERT INTO biz_rule_category
    (tenant_id, parent_id, category_code, category_name, sort_no, created_by, updated_by)
SELECT t.id, p.id, s.code, s.name, s.sort_no, '系统', '系统'
FROM sys_tenant t
CROSS JOIN tmp_rule_category_model s
JOIN biz_rule_category p ON p.tenant_id = t.id AND p.category_code = s.parent_code
WHERE s.lvl = 3
  AND NOT EXISTS (SELECT 1 FROM biz_rule_category c
                  WHERE c.tenant_id = t.id AND c.category_code = s.code);

INSERT INTO biz_rule_category
    (tenant_id, parent_id, category_code, category_name, sort_no, created_by, updated_by)
SELECT t.id, p.id, s.code, s.name, s.sort_no, '系统', '系统'
FROM sys_tenant t
CROSS JOIN tmp_rule_category_model s
JOIN biz_rule_category p ON p.tenant_id = t.id AND p.category_code = s.parent_code
WHERE s.lvl = 4
  AND NOT EXISTS (SELECT 1 FROM biz_rule_category c
                  WHERE c.tenant_id = t.id AND c.category_code = s.code);

-- 同步分类名称、排序和父级。
UPDATE biz_rule_category c
JOIN tmp_rule_category_model s ON s.code = c.category_code
LEFT JOIN biz_rule_category p
       ON p.tenant_id = c.tenant_id AND p.category_code = s.parent_code
SET c.parent_id = COALESCE(p.id, 0),
    c.category_name = s.name,
    c.sort_no = s.sort_no,
    c.updated_by = '系统';

-- 解除旧版“每条规则一个分类文件夹”等多余系统分类下的规则引用。
UPDATE biz_rule r
JOIN biz_rule_category c ON c.id = r.category_id
LEFT JOIN tmp_rule_category_model s ON s.code = c.category_code
SET r.category_id = NULL
WHERE s.code IS NULL
  AND c.built_in = 1;

-- 删除 V105 自创、但规则模型目录中不存在的系统分类；用户自建分类保留。
DELETE c FROM biz_rule_category c
LEFT JOIN tmp_rule_category_model s ON s.code = c.category_code
WHERE s.code IS NULL
  AND c.built_in = 1;

-- ------------------------------------------------------------
-- 52 条存量规则（含文件 41 条）挂到文档对应章节。
-- 文档之外的存量规则按主题挂一级分类或对应业务章节，不新增文档外分类。
-- ------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp_rule_model_mapping;
CREATE TEMPORARY TABLE tmp_rule_model_mapping (
    rule_code VARCHAR(40) NOT NULL PRIMARY KEY,
    category_code VARCHAR(64) NOT NULL
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO tmp_rule_model_mapping (rule_code, category_code) VALUES
('R-2025-033', 'COMPLIANCE'),
('R-2026-021', 'COMPLIANCE'),
('R-2026-025', 'COMPLIANCE'),
('R-2026-070', 'COMPLIANCE'),
('R-2026-102', 'COMPLIANCE'),
('R-2026-103', 'COMPLIANCE'),
('R-2026-104', 'COMPLIANCE'),
('R-2026-107', 'COMPLIANCE'),
('R-2026-108', 'COMPLIANCE'),
('R-2026-109', 'COMPLIANCE'),
('R-2026-110', 'COMPLIANCE'),

('R-2026-012', 'CONSISTENCY'),
('R-2026-061', 'CONSISTENCY'),
('R-2026-062', 'CONSISTENCY'),
('R-2026-063', 'CONSISTENCY'),
('R-2026-064', 'CONSISTENCY'),
('R-2026-065', 'CONSISTENCY'),
('R-2026-066', 'CONSISTENCY'),
('R-2026-067', 'CONSISTENCY'),
('R-2026-068', 'CONSISTENCY'),
('R-2026-069', 'CONSISTENCY'),
('R-2026-105', 'CONSISTENCY'),
('R-2026-106', 'CONSISTENCY'),

('R-2026-113', 'RAT_COST'),
('R-2026-111', 'RAT_FUND_PLAN'),
('R-2026-112', 'RAT_FUND_PLAN'),
('R-2026-114', 'RAT_FUND_PLAN'),
('R-2026-018', 'RAT_DEBT_COVERAGE'),
('R-2026-115', 'RAT_DEBT_COVERAGE'),

('R-2026-201', 'REV_HIGHWAY'),
('R-2026-202', 'REV_HIGHWAY'),
('R-2026-203', 'REV_RAILWAY'),
('R-2026-204', 'REV_RAILWAY'),
('R-2026-205', 'REV_URBAN_RAIL'),
('R-2026-206', 'REV_KINDERGARTEN'),
('R-2026-207', 'REV_KINDERGARTEN'),
('R-2026-208', 'REV_KINDERGARTEN'),
('R-2026-209', 'REV_VOCATIONAL'),
('R-2026-210', 'REV_VOCATIONAL'),
('R-2026-211', 'REV_VOCATIONAL'),
('R-2026-212', 'REV_VOCATIONAL'),
('R-2026-213', 'REV_HOSPITAL'),
('R-2026-214', 'REV_HOSPITAL'),
('R-2026-215', 'REV_HOSPITAL'),
('R-2026-216', 'REV_INDUSTRIAL'),
('R-2026-217', 'REV_INDUSTRIAL'),
('R-2026-218', 'REV_INDUSTRIAL'),
('R-2026-219', 'REV_GENERAL'),
('R-2026-220', 'REV_GENERAL'),
('R-2026-221', 'REV_GENERAL'),
('R-2026-222', 'REV_GENERAL'),
('R-2026-223', 'REV_GENERAL');

UPDATE biz_rule r
JOIN tmp_rule_model_mapping m ON m.rule_code = r.code
JOIN biz_rule_category c
       ON c.tenant_id = r.tenant_id AND c.category_code = m.category_code
SET r.category_id = c.id;

-- 分类收敛留痕。
INSERT INTO biz_rule_version (rule_id, rule_code, version_no, change_note, snapshot_json, operator, create_time)
SELECT r.id, r.code, 'V106', '按智能辅审规则模型章节收敛规则分类',
       JSON_OBJECT('name', r.name, 'analysisType', r.analysis_type,
                   'categoryId', r.category_id, 'l1', r.l1, 'l2', r.l2, 'status', r.status),
       '系统', NOW()
FROM biz_rule r
JOIN tmp_rule_model_mapping m ON m.rule_code = r.code
WHERE NOT EXISTS (
    SELECT 1 FROM biz_rule_version v
    WHERE v.rule_id = r.id AND v.version_no = 'V106'
);

-- 代码不再使用 built_in；完成旧分类清理后移除该标记列。
SET @ddl := (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE biz_rule_category DROP COLUMN built_in',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule_category' AND COLUMN_NAME = 'built_in');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

DROP TEMPORARY TABLE IF EXISTS tmp_rule_model_mapping;
DROP TEMPORARY TABLE IF EXISTS tmp_rule_category_model;
