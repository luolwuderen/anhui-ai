-- ============================================================
-- V105：规则评审分类树、七维评审属性与《智能辅审规则模型》全量归类
-- 1. biz_rule_category 支持页面自行维护多级规则分类；
-- 2. biz_rule 增加 category_id / review_dimension，保留既有 analysis_type 三分组；
-- 3. 按《智能辅审规则模型》章节初始化分类树，并将本地 52 条规则（含文件 41 条）归类；
-- 4. 分类与七维映射均可在后续通过页面/字典维护，不写死在前端。
-- 可重复执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_rule_category (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id     BIGINT       NOT NULL DEFAULT 1 COMMENT '所属租户',
    parent_id     BIGINT       NOT NULL DEFAULT 0 COMMENT '父分类ID，0为一级分类',
    category_code VARCHAR(64)  NOT NULL COMMENT '分类编码',
    category_name VARCHAR(100) NOT NULL COMMENT '分类名称',
    sort_no       INT          NOT NULL DEFAULT 0 COMMENT '排序号',
    built_in      TINYINT      NOT NULL DEFAULT 0 COMMENT '是否内置：1是0否',
    created_by    VARCHAR(64)  DEFAULT NULL COMMENT '创建人',
    updated_by    VARCHAR(64)  DEFAULT NULL COMMENT '更新人',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_rule_category_tenant_code (tenant_id, category_code),
    KEY idx_rule_category_tenant_parent (tenant_id, parent_id, sort_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '规则评审分类树';

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_rule ADD COLUMN category_id BIGINT DEFAULT NULL COMMENT ''规则分类ID（biz_rule_category.id）''',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule' AND COLUMN_NAME = 'category_id');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_rule ADD COLUMN review_dimension VARCHAR(32) DEFAULT NULL COMMENT ''七维评审分类编码''',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule' AND COLUMN_NAME = 'review_dimension');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule' AND INDEX_NAME = 'idx_rule_category_id');
SET @ddl := IF(@idx = 0,
    'CREATE INDEX idx_rule_category_id ON biz_rule(category_id)',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule' AND INDEX_NAME = 'idx_rule_dimension');
SET @ddl := IF(@idx = 0,
    'CREATE INDEX idx_rule_dimension ON biz_rule(review_dimension)',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 七维评审分类字典；analysis_type 三分组保持不变。
INSERT INTO sys_dict_type (code, name, status, tenant_id)
SELECT 'rule_review_dimension', '规则七维评审分类', 1, 1
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_type WHERE code = 'rule_review_dimension' AND tenant_id = 1
);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, tenant_id, remark)
SELECT 'rule_review_dimension', seed.code, seed.name, seed.sort, 1, 1, NULL
FROM (
    SELECT 'COMPLETENESS' AS code, '完整性' AS name, 1 AS sort
    UNION ALL SELECT 'NECESSITY', '必要性', 2
    UNION ALL SELECT 'FEASIBILITY', '可行性', 3
    UNION ALL SELECT 'MATURITY', '成熟度', 4
    UNION ALL SELECT 'ECONOMY', '经济性', 5
    UNION ALL SELECT 'RATIONALITY', '合理性', 6
    UNION ALL SELECT 'COMPLIANCE', '合规性', 7
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item d
    WHERE d.type_code = 'rule_review_dimension' AND d.code = seed.code AND d.tenant_id = 1
);

-- ------------------------------------------------------------
-- 《智能辅审规则模型》章节分类树
-- ------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp_rule_category_seed;
CREATE TEMPORARY TABLE tmp_rule_category_seed (
    lvl INT NOT NULL,
    code VARCHAR(64) NOT NULL PRIMARY KEY,
    parent_code VARCHAR(64) NULL,
    name VARCHAR(100) NOT NULL,
    sort_no INT NOT NULL
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO tmp_rule_category_seed (lvl, code, parent_code, name, sort_no) VALUES
-- 一级：保留文档三大评审类型
(1, 'COMPLIANCE', NULL, '合规性评审', 10),
(1, 'CONSISTENCY', NULL, '一致性评审', 20),
(1, 'RATIONALITY', NULL, '合理性评审', 30),

-- 合规性二级分类
(2, 'CMP_MATERIAL', 'COMPLIANCE', '申报材料合规', 10),
(2, 'CMP_DIRECTION', 'COMPLIANCE', '投向领域合规', 20),
(2, 'CMP_STATUS', 'COMPLIANCE', '项目状态合规', 30),
(2, 'CMP_MATURITY', 'COMPLIANCE', '项目成熟度', 40),
(2, 'CMP_CONTENT', 'COMPLIANCE', '申报材料内容完整', 50),

-- 材料合规三级分类
(3, 'MAT_IMPL', 'CMP_MATERIAL', '实施方案', 10),
(3, 'MAT_FIN', 'CMP_MATERIAL', '财评报告', 20),
(3, 'MAT_LAW', 'CMP_MATERIAL', '法律意见书', 30),
(3, 'MAT_APPROVAL', 'CMP_MATERIAL', '批复材料', 40),
(3, 'MAT_SUPPLEMENT', 'CMP_MATERIAL', '发行补充说明', 50),

-- 一致性二级分类
(2, 'CONS_DOC_DATA', 'CONSISTENCY', '一案两书与批复数据一致', 10),
(2, 'CONS_SUPPLEMENT', 'CONSISTENCY', '发行补充说明数据一致', 20),

-- 合理性二级分类
(2, 'RAT_REVENUE', 'RATIONALITY', '收入合理性', 10),
(2, 'RAT_COST', 'RATIONALITY', '成本合理性', 20),
(2, 'RAT_FUND_PLAN', 'RATIONALITY', '资金构成与使用计划', 30),
(2, 'RAT_DEBT_COVERAGE', 'RATIONALITY', '收益覆盖与偿债计划', 40),

-- 收入三级分类
(3, 'REV_TRANSPORT', 'RAT_REVENUE', '交通类主营收入', 10),
(3, 'REV_EDUCATION', 'RAT_REVENUE', '教育类主营收入', 20),
(3, 'REV_HEALTH', 'RAT_REVENUE', '医疗卫生类主营收入', 30),
(3, 'REV_INDUSTRIAL', 'RAT_REVENUE', '产业园区主营收入', 40),
(3, 'REV_GENERAL', 'RAT_REVENUE', '通用类收入', 50),

-- 收入四级分类
(4, 'REV_HIGHWAY', 'REV_TRANSPORT', '高速公路主营收入', 10),
(4, 'REV_RAILWAY', 'REV_TRANSPORT', '轨道交通主营收入', 20),
(4, 'REV_URBAN_RAIL', 'REV_TRANSPORT', '城市轨道交通主营收入', 30),
(4, 'REV_KINDERGARTEN', 'REV_EDUCATION', '幼儿园主营收入', 10),
(4, 'REV_VOCATIONAL', 'REV_EDUCATION', '职业院校主营收入', 20),
(4, 'REV_HOSPITAL', 'REV_HEALTH', '医院主营收入', 10);

-- 按租户和层级插入，父分类先于子分类落库。
INSERT INTO biz_rule_category
    (tenant_id, parent_id, category_code, category_name, sort_no, built_in, created_by, updated_by)
SELECT t.id, 0, s.code, s.name, s.sort_no, 1, '系统', '系统'
FROM sys_tenant t
CROSS JOIN tmp_rule_category_seed s
WHERE s.lvl = 1
  AND NOT EXISTS (
      SELECT 1 FROM biz_rule_category c
      WHERE c.tenant_id = t.id AND c.category_code = s.code
  );

INSERT INTO biz_rule_category
    (tenant_id, parent_id, category_code, category_name, sort_no, built_in, created_by, updated_by)
SELECT t.id, p.id, s.code, s.name, s.sort_no, 1, '系统', '系统'
FROM sys_tenant t
CROSS JOIN tmp_rule_category_seed s
JOIN biz_rule_category p ON p.tenant_id = t.id AND p.category_code = s.parent_code
WHERE s.lvl = 2
  AND NOT EXISTS (
      SELECT 1 FROM biz_rule_category c
      WHERE c.tenant_id = t.id AND c.category_code = s.code
  );

INSERT INTO biz_rule_category
    (tenant_id, parent_id, category_code, category_name, sort_no, built_in, created_by, updated_by)
SELECT t.id, p.id, s.code, s.name, s.sort_no, 1, '系统', '系统'
FROM sys_tenant t
CROSS JOIN tmp_rule_category_seed s
JOIN biz_rule_category p ON p.tenant_id = t.id AND p.category_code = s.parent_code
WHERE s.lvl = 3
  AND NOT EXISTS (
      SELECT 1 FROM biz_rule_category c
      WHERE c.tenant_id = t.id AND c.category_code = s.code
  );

INSERT INTO biz_rule_category
    (tenant_id, parent_id, category_code, category_name, sort_no, built_in, created_by, updated_by)
SELECT t.id, p.id, s.code, s.name, s.sort_no, 1, '系统', '系统'
FROM sys_tenant t
CROSS JOIN tmp_rule_category_seed s
JOIN biz_rule_category p ON p.tenant_id = t.id AND p.category_code = s.parent_code
WHERE s.lvl = 4
  AND NOT EXISTS (
      SELECT 1 FROM biz_rule_category c
      WHERE c.tenant_id = t.id AND c.category_code = s.code
  );

-- 同步各租户内置分类名称、排序和父级，保证迁移重复执行后的口径一致。
UPDATE biz_rule_category c
JOIN tmp_rule_category_seed s ON s.code = c.category_code
LEFT JOIN biz_rule_category p
       ON p.tenant_id = c.tenant_id AND p.category_code = s.parent_code
SET c.parent_id = COALESCE(p.id, 0),
    c.category_name = s.name,
    c.sort_no = s.sort_no,
    c.built_in = 1,
    c.updated_by = '系统';

-- ------------------------------------------------------------
-- 全量规则归类与七维属性（本地 52 条；其中文件规则 41 条）
-- ------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp_rule_classification;
CREATE TEMPORARY TABLE tmp_rule_classification (
    rule_code VARCHAR(40) NOT NULL PRIMARY KEY,
    category_code VARCHAR(64) NOT NULL,
    dimension_code VARCHAR(32) NOT NULL
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO tmp_rule_classification (rule_code, category_code, dimension_code) VALUES
-- 合规性：材料、投向、状态、成熟度、内容
('R-2025-033', 'MAT_IMPL', 'COMPLIANCE'),
('R-2026-021', 'MAT_IMPL', 'COMPLIANCE'),
('R-2026-025', 'CMP_CONTENT', 'COMPLIANCE'),
('R-2026-070', 'MAT_SUPPLEMENT', 'COMPLIANCE'),
('R-2026-102', 'MAT_FIN', 'COMPLIANCE'),
('R-2026-103', 'MAT_LAW', 'COMPLIANCE'),
('R-2026-104', 'MAT_APPROVAL', 'COMPLIANCE'),
('R-2026-107', 'CMP_DIRECTION', 'COMPLIANCE'),
('R-2026-108', 'CMP_STATUS', 'FEASIBILITY'),
('R-2026-109', 'CMP_MATURITY', 'MATURITY'),
('R-2026-110', 'CMP_CONTENT', 'COMPLETENESS'),

-- 一致性（评审维度归合理性）
('R-2026-012', 'CONS_DOC_DATA', 'RATIONALITY'),
('R-2026-061', 'CONS_DOC_DATA', 'RATIONALITY'),
('R-2026-062', 'CONS_DOC_DATA', 'RATIONALITY'),
('R-2026-063', 'CONS_DOC_DATA', 'RATIONALITY'),
('R-2026-064', 'CONS_SUPPLEMENT', 'RATIONALITY'),
('R-2026-065', 'CONS_DOC_DATA', 'RATIONALITY'),
('R-2026-066', 'CONS_SUPPLEMENT', 'FEASIBILITY'),
('R-2026-067', 'CONS_SUPPLEMENT', 'RATIONALITY'),
('R-2026-068', 'CONS_SUPPLEMENT', 'RATIONALITY'),
('R-2026-069', 'CONS_SUPPLEMENT', 'RATIONALITY'),
('R-2026-105', 'CONS_DOC_DATA', 'RATIONALITY'),
('R-2026-106', 'CONS_DOC_DATA', 'RATIONALITY'),

-- 成本、资金计划、收益覆盖
('R-2026-018', 'RAT_DEBT_COVERAGE', 'FEASIBILITY'),
('R-2026-111', 'RAT_FUND_PLAN', 'COMPLIANCE'),
('R-2026-112', 'RAT_FUND_PLAN', 'COMPLIANCE'),
('R-2026-113', 'RAT_COST', 'ECONOMY'),
('R-2026-114', 'RAT_FUND_PLAN', 'RATIONALITY'),
('R-2026-115', 'RAT_DEBT_COVERAGE', 'FEASIBILITY'),

-- 23 类收入
('R-2026-201', 'REV_HIGHWAY', 'RATIONALITY'),
('R-2026-202', 'REV_HIGHWAY', 'RATIONALITY'),
('R-2026-203', 'REV_RAILWAY', 'RATIONALITY'),
('R-2026-204', 'REV_RAILWAY', 'RATIONALITY'),
('R-2026-205', 'REV_URBAN_RAIL', 'RATIONALITY'),
('R-2026-206', 'REV_KINDERGARTEN', 'RATIONALITY'),
('R-2026-207', 'REV_KINDERGARTEN', 'RATIONALITY'),
('R-2026-208', 'REV_KINDERGARTEN', 'RATIONALITY'),
('R-2026-209', 'REV_VOCATIONAL', 'RATIONALITY'),
('R-2026-210', 'REV_VOCATIONAL', 'RATIONALITY'),
('R-2026-211', 'REV_VOCATIONAL', 'RATIONALITY'),
('R-2026-212', 'REV_VOCATIONAL', 'RATIONALITY'),
('R-2026-213', 'REV_HOSPITAL', 'RATIONALITY'),
('R-2026-214', 'REV_HOSPITAL', 'RATIONALITY'),
('R-2026-215', 'REV_HOSPITAL', 'RATIONALITY'),
('R-2026-216', 'REV_INDUSTRIAL', 'RATIONALITY'),
('R-2026-217', 'REV_INDUSTRIAL', 'RATIONALITY'),
('R-2026-218', 'REV_INDUSTRIAL', 'RATIONALITY'),
('R-2026-219', 'REV_GENERAL', 'RATIONALITY'),
('R-2026-220', 'REV_GENERAL', 'RATIONALITY'),
('R-2026-221', 'REV_GENERAL', 'RATIONALITY'),
('R-2026-222', 'REV_GENERAL', 'RATIONALITY'),
('R-2026-223', 'REV_GENERAL', 'RATIONALITY');

UPDATE biz_rule r
JOIN tmp_rule_classification m ON m.rule_code = r.code
JOIN biz_rule_category c
       ON c.tenant_id = r.tenant_id AND c.category_code = m.category_code
SET r.category_id = c.id,
    r.review_dimension = m.dimension_code;

-- 分类字段变更留痕（每个规则仅写一次 V105 版本记录）。
INSERT INTO biz_rule_version (rule_id, rule_code, version_no, change_note, snapshot_json, operator, create_time)
SELECT r.id, r.code, 'V105', '规则评审分类树与七维评审分类初始化',
       JSON_OBJECT('name', r.name, 'analysisType', r.analysis_type,
                   'reviewDimension', r.review_dimension, 'categoryId', r.category_id,
                   'l1', r.l1, 'l2', r.l2, 'status', r.status),
       '系统', NOW()
FROM biz_rule r
JOIN tmp_rule_classification m ON m.rule_code = r.code
WHERE NOT EXISTS (
    SELECT 1 FROM biz_rule_version v
    WHERE v.rule_id = r.id AND v.version_no = 'V105'
);

DROP TEMPORARY TABLE IF EXISTS tmp_rule_classification;
DROP TEMPORARY TABLE IF EXISTS tmp_rule_category_seed;
