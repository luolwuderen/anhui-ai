-- 末级指标三位流水编码统一从 001 开始（V110 曾按 ROW_NUMBER-1 从 000 开始）。
-- 同时修复页面早期允许手工改码造成的 code 与 short_code 不一致（如 IMPL-000 / 012）。
-- 规则表达式、规则测试用例 JSON、规则版本快照采用「旧码 -> 唯一占位符 -> 新码」两阶段替换，
-- 避免顺序 REPLACE 时把已替换出的新码再次替换（000->001 后又被 001->002 命中）。
-- 历史报告、复核依据与工作流运行快照属于已固化业务数据，沿用 V110 原则不回写。

SET SESSION group_concat_max_len = 1048576;

DROP TEMPORARY TABLE IF EXISTS tmp_indicator_code_map_117;

CREATE TEMPORARY TABLE tmp_indicator_code_map_117 (
    indicator_id BIGINT NOT NULL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    old_code VARCHAR(100) NOT NULL,
    new_code VARCHAR(100) NOT NULL,
    old_short_code VARCHAR(32),
    new_short_code VARCHAR(32) NOT NULL,
    UNIQUE KEY uk_old_indicator_code_117 (tenant_id, old_code),
    UNIQUE KEY uk_new_indicator_code_117 (tenant_id, new_code)
) ENGINE = Memory;

INSERT INTO tmp_indicator_code_map_117
    (indicator_id, tenant_id, old_code, new_code, old_short_code, new_short_code)
SELECT
    id,
    tenant_id,
    code,
    CONCAT(prefix_code, '-', LPAD(seq_no, 3, '0')),
    short_code,
    LPAD(seq_no, 3, '0')
FROM (
    SELECT
        i.id,
        i.tenant_id,
        i.code,
        i.short_code,
        p.code AS prefix_code,
        ROW_NUMBER() OVER (
            PARTITION BY i.tenant_id, i.parent_id
            ORDER BY i.sort_no ASC, i.id ASC
        ) AS seq_no
    FROM biz_indicator i
    INNER JOIN biz_indicator p
        ON p.id = i.parent_id AND p.tenant_id = i.tenant_id
    WHERE i.level = 2
) ranked_indicator;

-- biz_indicator.code 有租户内唯一约束，先统一改成临时编码，再写入最终编码，避免移位过程中撞唯一键。
UPDATE biz_indicator i
INNER JOIN tmp_indicator_code_map_117 m
    ON i.id = m.indicator_id AND i.tenant_id = m.tenant_id
SET i.code = CONCAT('__V117TMP', m.indicator_id, '__');

UPDATE biz_indicator i
INNER JOIN tmp_indicator_code_map_117 m
    ON i.id = m.indicator_id AND i.tenant_id = m.tenant_id
SET i.code = m.new_code,
    i.short_code = m.new_short_code;

-- 指标值、同义词、评测记录中的单值编码（这些表无编码唯一索引，可直接按映射更新）。
UPDATE biz_indicator_value v
INNER JOIN tmp_indicator_code_map_117 m
    ON v.tenant_id = m.tenant_id
   AND v.indicator_code = m.old_code COLLATE utf8mb4_bin
SET v.indicator_code = m.new_code;

UPDATE biz_indicator_synonym s
INNER JOIN tmp_indicator_code_map_117 m
    ON s.tenant_id = m.tenant_id
   AND s.indicator_code = m.old_code COLLATE utf8mb4_bin
SET s.indicator_code = m.new_code;

UPDATE biz_indicator_eval e
INNER JOIN tmp_indicator_code_map_117 m
    ON e.tenant_id = m.tenant_id
   AND e.indicator_code = m.old_code COLLATE utf8mb4_bin
SET e.indicator_code = m.new_code;

-- 不同租户若存在相同旧码，文本替换只需要一份去重映射。
DROP TEMPORARY TABLE IF EXISTS tmp_indicator_code_text_117;

CREATE TEMPORARY TABLE tmp_indicator_code_text_117 (
    old_code VARCHAR(100) NOT NULL PRIMARY KEY,
    new_code VARCHAR(100) NOT NULL,
    token VARCHAR(120) NOT NULL UNIQUE KEY
) ENGINE = Memory;

INSERT INTO tmp_indicator_code_text_117 (old_code, new_code, token)
SELECT
    old_code,
    MIN(new_code),
    CONCAT('@V117C', MIN(indicator_id), '@')
FROM tmp_indicator_code_map_117
GROUP BY old_code;

-- 阶段一：旧码 -> 占位符。
SELECT CONCAT(
    'UPDATE biz_rule SET expression = ',
    REPEAT('REPLACE(', COUNT(*)),
    'expression',
    GROUP_CONCAT(
        CONCAT(', ', QUOTE(old_code), ', ', QUOTE(token), ')')
        ORDER BY old_code
        SEPARATOR ''
    ),
    ';'
) INTO @rule_expr_to_token_sql_117
FROM tmp_indicator_code_text_117;

SET @rule_expr_to_token_sql_117 = IFNULL(@rule_expr_to_token_sql_117, 'SELECT 1');
PREPARE stmt_rule_expr_token_117 FROM @rule_expr_to_token_sql_117;
EXECUTE stmt_rule_expr_token_117;
DEALLOCATE PREPARE stmt_rule_expr_token_117;

SELECT CONCAT(
    'UPDATE biz_rule_case SET input_json = ',
    REPEAT('REPLACE(', COUNT(*)),
    'input_json',
    GROUP_CONCAT(
        CONCAT(', ', QUOTE(old_code), ', ', QUOTE(token), ')')
        ORDER BY old_code
        SEPARATOR ''
    ),
    ';'
) INTO @rule_case_to_token_sql_117
FROM tmp_indicator_code_text_117;

SET @rule_case_to_token_sql_117 = IFNULL(@rule_case_to_token_sql_117, 'SELECT 1');
PREPARE stmt_rule_case_token_117 FROM @rule_case_to_token_sql_117;
EXECUTE stmt_rule_case_token_117;
DEALLOCATE PREPARE stmt_rule_case_token_117;

SELECT CONCAT(
    'UPDATE biz_rule_version SET snapshot_json = ',
    REPEAT('REPLACE(', COUNT(*)),
    'snapshot_json',
    GROUP_CONCAT(
        CONCAT(', ', QUOTE(old_code), ', ', QUOTE(token), ')')
        ORDER BY old_code
        SEPARATOR ''
    ),
    ';'
) INTO @rule_ver_to_token_sql_117
FROM tmp_indicator_code_text_117;

SET @rule_ver_to_token_sql_117 = IFNULL(@rule_ver_to_token_sql_117, 'SELECT 1');
PREPARE stmt_rule_ver_token_117 FROM @rule_ver_to_token_sql_117;
EXECUTE stmt_rule_ver_token_117;
DEALLOCATE PREPARE stmt_rule_ver_token_117;

-- 阶段二：占位符 -> 新码。
SELECT CONCAT(
    'UPDATE biz_rule SET expression = ',
    REPEAT('REPLACE(', COUNT(*)),
    'expression',
    GROUP_CONCAT(
        CONCAT(', ', QUOTE(token), ', ', QUOTE(new_code), ')')
        ORDER BY old_code
        SEPARATOR ''
    ),
    ';'
) INTO @rule_expr_to_new_sql_117
FROM tmp_indicator_code_text_117;

SET @rule_expr_to_new_sql_117 = IFNULL(@rule_expr_to_new_sql_117, 'SELECT 1');
PREPARE stmt_rule_expr_new_117 FROM @rule_expr_to_new_sql_117;
EXECUTE stmt_rule_expr_new_117;
DEALLOCATE PREPARE stmt_rule_expr_new_117;

SELECT CONCAT(
    'UPDATE biz_rule_case SET input_json = ',
    REPEAT('REPLACE(', COUNT(*)),
    'input_json',
    GROUP_CONCAT(
        CONCAT(', ', QUOTE(token), ', ', QUOTE(new_code), ')')
        ORDER BY old_code
        SEPARATOR ''
    ),
    ';'
) INTO @rule_case_to_new_sql_117
FROM tmp_indicator_code_text_117;

SET @rule_case_to_new_sql_117 = IFNULL(@rule_case_to_new_sql_117, 'SELECT 1');
PREPARE stmt_rule_case_new_117 FROM @rule_case_to_new_sql_117;
EXECUTE stmt_rule_case_new_117;
DEALLOCATE PREPARE stmt_rule_case_new_117;

SELECT CONCAT(
    'UPDATE biz_rule_version SET snapshot_json = ',
    REPEAT('REPLACE(', COUNT(*)),
    'snapshot_json',
    GROUP_CONCAT(
        CONCAT(', ', QUOTE(token), ', ', QUOTE(new_code), ')')
        ORDER BY old_code
        SEPARATOR ''
    ),
    ';'
) INTO @rule_ver_to_new_sql_117
FROM tmp_indicator_code_text_117;

SET @rule_ver_to_new_sql_117 = IFNULL(@rule_ver_to_new_sql_117, 'SELECT 1');
PREPARE stmt_rule_ver_new_117 FROM @rule_ver_to_new_sql_117;
EXECUTE stmt_rule_ver_new_117;
DEALLOCATE PREPARE stmt_rule_ver_new_117;

DROP TEMPORARY TABLE IF EXISTS tmp_indicator_code_text_117;
DROP TEMPORARY TABLE IF EXISTS tmp_indicator_code_map_117;
