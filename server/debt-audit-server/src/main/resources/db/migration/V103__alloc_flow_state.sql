-- ============================================================
-- V103：省市上报/退回流转状态机（分层任务承载）
-- 口径：审核任务 configJson.auditTier=CITY/PROVINCE 决定本层级；
--      市级任务复核通过 -> PROVINCE_REPORTED；
--      省级任务复核通过 -> REVIEW_DONE；
--      任一等级不通过/依据不足 -> RETURNED（市退区县、省退地市）。
-- 说明：不重开既有复核档案；省厅复核由 PROVINCE 层级任务/轮次承载。
--      DDL、字典与回填均可重复执行。
-- ============================================================

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_assignment ADD COLUMN flow_status VARCHAR(32) NOT NULL DEFAULT ''REVIEW_PENDING'' COMMENT ''流转状态：AI_PENDING/REVIEW_PENDING/PROVINCE_REPORTED/RETURNED/REVIEW_DONE'' AFTER assign_type',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_assignment' AND COLUMN_NAME = 'flow_status');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_assignment ADD COLUMN flow_run_project_id BIGINT DEFAULT NULL COMMENT ''流转状态对应的执行项目 ID'' AFTER flow_status',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_assignment' AND COLUMN_NAME = 'flow_run_project_id');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_assignment ADD COLUMN flow_remark VARCHAR(500) DEFAULT NULL COMMENT ''最近上报/退回/完成意见'' AFTER flow_run_project_id',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_assignment' AND COLUMN_NAME = 'flow_remark');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_assignment ADD COLUMN reported_at DATETIME DEFAULT NULL COMMENT ''上报省厅时间'' AFTER flow_remark',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_assignment' AND COLUMN_NAME = 'reported_at');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_assignment ADD COLUMN returned_at DATETIME DEFAULT NULL COMMENT ''最近退回时间'' AFTER reported_at',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_assignment' AND COLUMN_NAME = 'returned_at');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_assignment ADD COLUMN finished_at DATETIME DEFAULT NULL COMMENT ''省厅审核完成时间'' AFTER returned_at',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_assignment' AND COLUMN_NAME = 'finished_at');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_assignment ADD COLUMN return_target VARCHAR(16) DEFAULT NULL COMMENT ''退回目标：COUNTY/CITY'' AFTER finished_at',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_assignment' AND COLUMN_NAME = 'return_target');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx := (SELECT IF(COUNT(*) = 0,
    'CREATE INDEX idx_assignment_flow ON biz_project_assignment (tenant_id, audit_tier, flow_status)',
    'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_assignment' AND INDEX_NAME = 'idx_assignment_flow');
PREPARE stmt FROM @idx; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_flow_log ADD COLUMN from_tier VARCHAR(16) DEFAULT NULL COMMENT ''流转前层级：CITY/PROVINCE/COUNTY'' AFTER action',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_flow_log' AND COLUMN_NAME = 'from_tier');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_flow_log ADD COLUMN to_tier VARCHAR(16) DEFAULT NULL COMMENT ''流转后层级：CITY/PROVINCE/COUNTY'' AFTER from_tier',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_flow_log' AND COLUMN_NAME = 'to_tier');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 存量分配按最近一轮执行项目状态补齐（仅处理尚未记录轮次的行，避免覆盖运行期状态）
UPDATE biz_project_assignment a
LEFT JOIN biz_task_run_project rp
    ON rp.task_id = a.task_id
   AND rp.project_id = a.project_id
   AND rp.id = (
       SELECT MAX(rp2.id)
       FROM biz_task_run_project rp2
       WHERE rp2.task_id = a.task_id
         AND rp2.project_id = a.project_id
   )
SET
    a.flow_run_project_id = rp.id,
    a.flow_status = CASE
        WHEN rp.id IS NULL OR rp.status IN ('PENDING', 'RUNNING') THEN 'AI_PENDING'
        WHEN rp.review_status = 'DONE'
             AND rp.review_result = 'PASS'
             AND a.audit_tier = 'CITY' THEN 'PROVINCE_REPORTED'
        WHEN rp.review_status = 'DONE'
             AND rp.review_result IN ('FAIL', 'INSUFFICIENT') THEN 'RETURNED'
        WHEN rp.review_status = 'DONE' THEN 'REVIEW_DONE'
        ELSE 'REVIEW_PENDING'
    END,
    a.reported_at = CASE
        WHEN rp.review_status = 'DONE' AND rp.review_result = 'PASS'
             AND a.audit_tier = 'CITY' THEN rp.review_time
        ELSE NULL
    END,
    a.returned_at = CASE
        WHEN rp.review_status = 'DONE' AND rp.review_result IN ('FAIL', 'INSUFFICIENT')
            THEN rp.review_time
        ELSE NULL
    END,
    a.return_target = CASE
        WHEN rp.review_status = 'DONE' AND rp.review_result IN ('FAIL', 'INSUFFICIENT')
            THEN CASE WHEN a.audit_tier = 'PROVINCE' THEN 'CITY' ELSE 'COUNTY' END
        ELSE NULL
    END,
    a.finished_at = CASE
        WHEN rp.review_status = 'DONE' AND rp.review_result = 'PASS'
             AND a.audit_tier = 'PROVINCE' THEN rp.review_time
        ELSE NULL
    END
WHERE a.flow_run_project_id IS NULL;

-- 流转动作字典
INSERT INTO sys_dict_item (type_code, code, name, sort, status, tenant_id, remark)
SELECT 'alloc_flow_action', seed.code, seed.name, seed.sort, 1, 1, NULL
FROM (
    SELECT 'REPORT_PROVINCE' AS code, '上报省厅' AS name, 10 AS sort
    UNION ALL SELECT 'REVIEW_COMPLETE', '审核完成', 11
    UNION ALL SELECT 'RETURN_COUNTY', '退回区县', 12
    UNION ALL SELECT 'RETURN_CITY', '退回地市', 13
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item d
    WHERE d.type_code = 'alloc_flow_action' AND d.code = seed.code AND d.tenant_id = 1
);

UPDATE sys_dict_item
SET name = '已上报省厅', remark = '市级复核通过后上报'
WHERE type_code = 'alloc_flow_status' AND code = 'PROVINCE_REPORTED' AND tenant_id = 1;

UPDATE sys_dict_item
SET name = '已退回', remark = '市级退回区县或省级退回地市补正'
WHERE type_code = 'alloc_flow_status' AND code = 'RETURNED' AND tenant_id = 1;

UPDATE sys_dict_item
SET remark = '省厅复核通过，审核完成并同步中间库'
WHERE type_code = 'alloc_flow_status' AND code = 'REVIEW_DONE' AND tenant_id = 1;

-- 当前节点字典（仅展示编码，不放任务审核层级字典，避免任务表单多出区县选项）
INSERT INTO sys_dict_type (code, name, status, tenant_id)
SELECT 'alloc_flow_node', '分配流转节点', 1, 1
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_type WHERE code = 'alloc_flow_node' AND tenant_id = 1
);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, tenant_id, remark)
SELECT 'alloc_flow_node', seed.code, seed.name, seed.sort, 1, 1, NULL
FROM (
    SELECT 'PENDING' AS code, '待分配' AS name, 1 AS sort
    UNION ALL SELECT 'AI_PENDING', '智能审核', 2
    UNION ALL SELECT 'REVIEW_PENDING', '人工复核', 3
    UNION ALL SELECT 'PROVINCE_REPORTED', '已上报省厅', 4
    UNION ALL SELECT 'REVIEW_DONE', '审核完成', 5
    UNION ALL SELECT 'RETURN_COUNTY', '退回区县（同步中间库）', 6
    UNION ALL SELECT 'RETURN_CITY', '退回地市', 7
    UNION ALL SELECT 'COUNTY', '区县', 8
    UNION ALL SELECT 'CITY', '地市', 9
    UNION ALL SELECT 'PROVINCE', '省厅', 10
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item d
    WHERE d.type_code = 'alloc_flow_node' AND d.code = seed.code AND d.tenant_id = 1
);
