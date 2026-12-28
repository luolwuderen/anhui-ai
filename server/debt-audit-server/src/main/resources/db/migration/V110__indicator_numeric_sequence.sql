-- 指标末级编码流水段由「分类字母 + 两位序号」调整为「三位数字序号，从 000 开始」。
-- 例：IMPL-A01 -> IMPL-000，IMPL-A10 -> IMPL-009；各一级分类独立编号。
-- 脚本仅处理仍带旧流水段（PREFIX-X99）的记录，支持在已迁移库上重复执行。

DROP TEMPORARY TABLE IF EXISTS tmp_indicator_code_map_110;

CREATE TEMPORARY TABLE tmp_indicator_code_map_110 (
    indicator_id BIGINT NOT NULL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    old_code VARCHAR(100) NOT NULL,
    new_code VARCHAR(100) NOT NULL,
    old_short_code VARCHAR(32),
    new_short_code VARCHAR(32) NOT NULL,
    UNIQUE KEY uk_old_indicator_code (tenant_id, old_code),
    UNIQUE KEY uk_new_indicator_code (tenant_id, new_code)
) ENGINE = Memory;

INSERT INTO tmp_indicator_code_map_110
    (indicator_id, tenant_id, old_code, new_code, old_short_code, new_short_code)
SELECT
    i.id,
    i.tenant_id,
    i.code,
    CONCAT(p.code, '-', LPAD(CAST(ROW_NUMBER() OVER (
        PARTITION BY i.tenant_id, i.parent_id
        ORDER BY i.sort_no ASC, i.id ASC
    ) AS UNSIGNED) - 1, 3, '0')),
    i.short_code,
    LPAD(CAST(ROW_NUMBER() OVER (
        PARTITION BY i.tenant_id, i.parent_id
        ORDER BY i.sort_no ASC, i.id ASC
    ) AS UNSIGNED) - 1, 3, '0')
FROM biz_indicator i
INNER JOIN biz_indicator p ON p.id = i.parent_id AND p.tenant_id = i.tenant_id
WHERE i.level = 2
  AND i.code REGEXP '-[A-Z][0-9]{2}$';

-- 指标主数据编码与短码。
UPDATE biz_indicator i
INNER JOIN tmp_indicator_code_map_110 m
    ON i.id = m.indicator_id AND i.tenant_id = m.tenant_id
SET i.code = m.new_code,
    i.short_code = m.new_short_code;

-- 指标值、同义词、评测记录中的单值编码。
UPDATE biz_indicator_value v
INNER JOIN tmp_indicator_code_map_110 m
    ON v.tenant_id = m.tenant_id
   AND v.indicator_code = m.old_code COLLATE utf8mb4_bin
SET v.indicator_code = m.new_code;

UPDATE biz_indicator_synonym s
INNER JOIN tmp_indicator_code_map_110 m
    ON s.tenant_id = m.tenant_id
   AND s.indicator_code = m.old_code COLLATE utf8mb4_bin
SET s.indicator_code = m.new_code;

UPDATE biz_indicator_eval e
INNER JOIN tmp_indicator_code_map_110 m
    ON e.tenant_id = m.tenant_id
   AND e.indicator_code = m.old_code COLLATE utf8mb4_bin
SET e.indicator_code = m.new_code;

-- 规则表达式可能在同一行包含多个指标编码，使用嵌套 REPLACE 全量替换。
SET SESSION group_concat_max_len = 1048576;

SELECT CONCAT(
    'UPDATE biz_rule SET expression = ',
    REPEAT('REPLACE(', COUNT(*)),
    'expression',
    GROUP_CONCAT(
        CONCAT(', ', QUOTE(old_code), ', ', QUOTE(new_code), ')')
        ORDER BY tenant_id, indicator_id
        SEPARATOR ''
    ),
    ' WHERE expression REGEXP ''(IMPL|FIN|LAW|UNIT|APR|CUS[0-9]+)-[A-Z][0-9]{2}'';'
) INTO @rule_expr_sql_110
FROM tmp_indicator_code_map_110;

SET @rule_expr_sql_110 = IFNULL(@rule_expr_sql_110, 'SELECT 1');
PREPARE stmt_rule_expr_110 FROM @rule_expr_sql_110;
EXECUTE stmt_rule_expr_110;
DEALLOCATE PREPARE stmt_rule_expr_110;

-- 规则测试用例输入 JSON。
SELECT CONCAT(
    'UPDATE biz_rule_case SET input_json = ',
    REPEAT('REPLACE(', COUNT(*)),
    'input_json',
    GROUP_CONCAT(
        CONCAT(', ', QUOTE(old_code), ', ', QUOTE(new_code), ')')
        ORDER BY tenant_id, indicator_id
        SEPARATOR ''
    ),
    ' WHERE input_json REGEXP ''(IMPL|FIN|LAW|UNIT|APR|CUS[0-9]+)-[A-Z][0-9]{2}'';'
) INTO @rule_case_sql_110
FROM tmp_indicator_code_map_110;

SET @rule_case_sql_110 = IFNULL(@rule_case_sql_110, 'SELECT 1');
PREPARE stmt_rule_case_110 FROM @rule_case_sql_110;
EXECUTE stmt_rule_case_110;
DEALLOCATE PREPARE stmt_rule_case_110;

-- 规则版本快照是可回滚的当前规则定义，随编码重命名同步，避免回滚后引用失效。
SELECT CONCAT(
    'UPDATE biz_rule_version SET snapshot_json = ',
    REPEAT('REPLACE(', COUNT(*)),
    'snapshot_json',
    GROUP_CONCAT(
        CONCAT(', ', QUOTE(old_code), ', ', QUOTE(new_code), ')')
        ORDER BY tenant_id, indicator_id
        SEPARATOR ''
    ),
    ' WHERE snapshot_json REGEXP ''(IMPL|FIN|LAW|UNIT|APR|CUS[0-9]+)-[A-Z][0-9]{2}'';'
) INTO @rule_version_sql_110
FROM tmp_indicator_code_map_110;

SET @rule_version_sql_110 = IFNULL(@rule_version_sql_110, 'SELECT 1');
PREPARE stmt_rule_version_110 FROM @rule_version_sql_110;
EXECUTE stmt_rule_version_110;
DEALLOCATE PREPARE stmt_rule_version_110;

DROP TEMPORARY TABLE IF EXISTS tmp_indicator_code_map_110;

-- 说明：biz_audit_report(_item)、biz_task_run_project_item、biz_workflow_run 中的
-- 历史报告、复核依据和运行 JSON 属于已固化的业务快照，本次不回写，保留当时编码。
