-- ============================================================
-- V111：拆分 maturity 的“材料完整度”和“债券期限”语义
--
-- 背景：
--   biz_project.maturity 自 V3 起注释为“资料成熟度（百分比）”，页面也按百分比展示；
--   但报告渲染曾把该字段追加“年”作为债券期限，且项目导入无条件写入 33。
--   本迁移：
--     1. 项目主表新增 material_completeness，按必传材料实际上传情况重算；
--     2. 项目主表新增 bond_term，从一户式档案回填债券期限；
--     3. 试点快照表 maturity 更名为 material_completeness，保留历史快照值；
--     4. 完成过渡后删除语义含糊的旧 maturity 列。
-- 可重复执行：DDL 均先查 information_schema，数据回填本身幂等。
-- ============================================================

-- 1. biz_project.material_completeness
SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project ADD COLUMN material_completeness INT DEFAULT NULL COMMENT ''材料完整度（百分比，按必传材料上传情况计算；未登记必传材料为空）'' AFTER apply_amount',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project' AND COLUMN_NAME = 'material_completeness');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. biz_project.bond_term
SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project ADD COLUMN bond_term VARCHAR(60) DEFAULT NULL COMMENT ''债券期限（文本，例如 20 年（含建设期 2 年））'' AFTER material_completeness',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project' AND COLUMN_NAME = 'bond_term');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3. 按当前必传材料上传情况重算完整度；没有必传材料时置空，避免沿用无法核实的演示/导入默认值。
UPDATE biz_project p
LEFT JOIN (
    SELECT project_id,
           ROUND(100 * SUM(CASE WHEN required_flag = 1 AND uploaded_flag = 1 THEN 1 ELSE 0 END)
                 / NULLIF(SUM(CASE WHEN required_flag = 1 THEN 1 ELSE 0 END), 0)) AS completeness
    FROM biz_project_file
    GROUP BY project_id
) f ON f.project_id = p.id
SET p.material_completeness = f.completeness;

-- 4. 债券期限优先取一户式档案中的既有文本。
UPDATE biz_project p
JOIN biz_project_archive a ON a.project_id = p.id
SET p.bond_term = NULLIF(TRIM(a.bond_term), '')
WHERE p.bond_term IS NULL
  AND NULLIF(TRIM(a.bond_term), '') IS NOT NULL;

-- 5. 试点项目表是创建批次时的快照；仅做语义更名并保留快照数值。
SET @ddl := (SELECT IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_pilot_project'
              AND COLUMN_NAME = 'material_completeness') = 0
    AND EXISTS (SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_pilot_project'
              AND COLUMN_NAME = 'maturity'),
    'ALTER TABLE biz_pilot_project CHANGE COLUMN maturity material_completeness INT DEFAULT NULL COMMENT ''材料完整度快照（百分比）''',
    'SELECT 1'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 6. 删除项目主表旧字段，后续统一读写两个语义明确的新字段。
SET @ddl := (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE biz_project DROP COLUMN maturity',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project' AND COLUMN_NAME = 'maturity');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
