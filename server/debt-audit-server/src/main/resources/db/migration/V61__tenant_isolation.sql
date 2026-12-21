-- ============================================================
-- V61 多级部署与租户隔离（T11-12）
-- 1. 新增租户表 sys_tenant，内置默认租户 id=1
-- 2. sys_user 记录归属租户；60 张业务表与参数/字典表增加 tenant_id
-- 3. 唯一键加租户前缀，避免不同租户业务编码互相占用
-- 4. 租户管理菜单与按钮权限点
-- 说明：全部采用 information_schema 判断 + 动态 DDL，可重复执行
-- ============================================================

-- 1. 租户表
CREATE TABLE IF NOT EXISTS sys_tenant (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '租户主键',
    tenant_code VARCHAR(64) NOT NULL COMMENT '租户编码',
    tenant_name VARCHAR(100) NOT NULL COMMENT '租户名称',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '0 停用 1 启用',
    remark VARCHAR(255) DEFAULT NULL COMMENT '备注',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_code (tenant_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '租户';

INSERT IGNORE INTO sys_tenant (id, tenant_code, tenant_name, status, remark) VALUES
(1, 'DEFAULT', '默认租户', 1, '系统内置默认租户，存量数据全部归属该租户');

-- 2. sys_user 归属租户（用户/角色/菜单等平台表不参与行级隔离）
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE sys_user ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''归属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE sys_user ADD INDEX idx_user_tenant (tenant_id)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND INDEX_NAME = 'idx_user_tenant');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3. 业务表与参数/字典表增加 tenant_id（存量行自动落默认租户 1）
-- biz_ai_prompt
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_ai_prompt ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_ai_prompt' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_ai_prompt_ab
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_ai_prompt_ab ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_ai_prompt_ab' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_ai_prompt_ab_detail
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_ai_prompt_ab_detail ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_ai_prompt_ab_detail' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_ai_usage
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_ai_usage ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_ai_usage' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_audit_report
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_audit_report ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_audit_report' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_audit_report_item
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_audit_report_item ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_audit_report_item' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_audit_report_pdf
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_audit_report_pdf ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_audit_report_pdf' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_indicator
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_indicator ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_indicator' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_indicator_eval
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_indicator_eval ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_indicator_eval' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_indicator_synonym
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_indicator_synonym ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_indicator_synonym' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_indicator_synonym_word
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_indicator_synonym_word ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_indicator_synonym_word' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_indicator_value
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_indicator_value ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_indicator_value' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_indicator_value_log
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_indicator_value_log ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_indicator_value_log' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_kb_chunk
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_kb_chunk ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_chunk' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_kb_doc
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_kb_doc ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_doc' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_kb_lib
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_kb_lib ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_lib' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_kb_search_cache
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_kb_search_cache ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_search_cache' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_parse_log
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_parse_log ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_parse_log' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_parse_sensitive_hit
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_parse_sensitive_hit ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_parse_sensitive_hit' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_parse_task
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_parse_task ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_parse_task' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_pilot_batch
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_pilot_batch ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_pilot_batch' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_pilot_project
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_pilot_project ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_pilot_project' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_project
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_project ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_project_approval
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_project_approval ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_approval' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_project_archive
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_project_archive ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_archive' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_project_candidate
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_project_candidate ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_candidate' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_project_declare
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_project_declare ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_declare' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_project_file
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_project_file ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_file' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_project_income
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_project_income ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_income' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_project_record
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_project_record ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_record' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_project_rule_exclude
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_project_rule_exclude ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_rule_exclude' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_quality_sample
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_quality_sample ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_quality_sample' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rag_eval_batch
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rag_eval_batch ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rag_eval_batch' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rag_eval_case
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rag_eval_case ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rag_eval_case' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rag_eval_detail
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rag_eval_detail ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rag_eval_detail' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_report_annotation
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_report_annotation ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_report_annotation' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_report_template
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_report_template ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_report_template' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_report_template_version
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_report_template_version ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_report_template_version' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rule
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rule_case
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule_case ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule_case' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rule_conclusion_elem
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule_conclusion_elem ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule_conclusion_elem' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rule_conclusion_item
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule_conclusion_item ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule_conclusion_item' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rule_ocr_item
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule_ocr_item ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule_ocr_item' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rule_project_rule
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule_project_rule ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule_project_rule' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rule_risk_rule
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule_risk_rule ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule_risk_rule' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rule_seal_item
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule_seal_item ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule_seal_item' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rule_strategy
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule_strategy ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule_strategy' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rule_strategy_rel
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule_strategy_rel ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule_strategy_rel' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rule_version
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule_version ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule_version' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_sensitive_word
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_sensitive_word ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sensitive_word' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_sync_cursor
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_sync_cursor ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sync_cursor' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_sync_log
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_sync_log ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sync_log' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_sync_result
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_sync_result ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sync_result' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_task
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_task ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_task_project
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_task_project ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task_project' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_task_run
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_task_run ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task_run' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_task_run_project
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_task_run_project ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task_run_project' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_task_run_project_item
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_task_run_project_item ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task_run_project_item' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_workflow
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_workflow ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_workflow_run
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_workflow_run ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow_run' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- sys_param
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE sys_param ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_param' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- sys_dict_type
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE sys_dict_type ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_dict_type' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- sys_dict_item
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE sys_dict_item ADD COLUMN tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT ''所属租户''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_dict_item' AND COLUMN_NAME = 'tenant_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 4. 高频租户过滤表的二级索引
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_project ADD INDEX idx_project_tenant (tenant_id)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project' AND INDEX_NAME = 'idx_project_tenant');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_task ADD INDEX idx_task_tenant (tenant_id)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task' AND INDEX_NAME = 'idx_task_tenant');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_task_run ADD INDEX idx_task_run_tenant (tenant_id)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task_run' AND INDEX_NAME = 'idx_task_run_tenant');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_kb_lib ADD INDEX idx_kb_lib_tenant (tenant_id)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_lib' AND INDEX_NAME = 'idx_kb_lib_tenant');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_kb_doc ADD INDEX idx_kb_doc_tenant (tenant_id)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_doc' AND INDEX_NAME = 'idx_kb_doc_tenant');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_kb_chunk ADD INDEX idx_kb_chunk_tenant (tenant_id)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_chunk' AND INDEX_NAME = 'idx_kb_chunk_tenant');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule ADD INDEX idx_rule_tenant (tenant_id)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule' AND INDEX_NAME = 'idx_rule_tenant');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_audit_report ADD INDEX idx_report_tenant (tenant_id)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_audit_report' AND INDEX_NAME = 'idx_report_tenant');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_ai_usage ADD INDEX idx_ai_usage_tenant (tenant_id)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_ai_usage' AND INDEX_NAME = 'idx_ai_usage_tenant');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 5. 唯一键加租户前缀：仅调整列名不含全局主键的索引
-- biz_ai_prompt.uk_ai_prompt_scene_variant_version
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_ai_prompt DROP INDEX uk_ai_prompt_scene_variant_version',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_ai_prompt' AND INDEX_NAME = 'uk_ai_prompt_scene_variant_version');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_ai_prompt ADD UNIQUE KEY uk_ai_prompt_scene_variant_version (tenant_id, scene, variant, version)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_ai_prompt' AND INDEX_NAME = 'uk_ai_prompt_scene_variant_version'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_ai_prompt_ab.uk_ai_prompt_ab_no
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_ai_prompt_ab DROP INDEX uk_ai_prompt_ab_no',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_ai_prompt_ab' AND INDEX_NAME = 'uk_ai_prompt_ab_no');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_ai_prompt_ab ADD UNIQUE KEY uk_ai_prompt_ab_no (tenant_id, ab_no)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_ai_prompt_ab' AND INDEX_NAME = 'uk_ai_prompt_ab_no'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_audit_report.uk_report_no
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_audit_report DROP INDEX uk_report_no',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_audit_report' AND INDEX_NAME = 'uk_report_no');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_audit_report ADD UNIQUE KEY uk_report_no (tenant_id, report_no)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_audit_report' AND INDEX_NAME = 'uk_report_no'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_indicator.uk_indicator_code
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_indicator DROP INDEX uk_indicator_code',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_indicator' AND INDEX_NAME = 'uk_indicator_code');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_indicator ADD UNIQUE KEY uk_indicator_code (tenant_id, code)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_indicator' AND INDEX_NAME = 'uk_indicator_code'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_kb_lib.uk_kb_lib_name
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_kb_lib DROP INDEX uk_kb_lib_name',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_lib' AND INDEX_NAME = 'uk_kb_lib_name');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_kb_lib ADD UNIQUE KEY uk_kb_lib_name (tenant_id, name)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_lib' AND INDEX_NAME = 'uk_kb_lib_name'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_kb_search_cache.uk_kb_search_cache_key
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_kb_search_cache DROP INDEX uk_kb_search_cache_key',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_search_cache' AND INDEX_NAME = 'uk_kb_search_cache_key');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_kb_search_cache ADD UNIQUE KEY uk_kb_search_cache_key (tenant_id, cache_key)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_search_cache' AND INDEX_NAME = 'uk_kb_search_cache_key'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_pilot_batch.uk_pilot_batch_no
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_pilot_batch DROP INDEX uk_pilot_batch_no',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_pilot_batch' AND INDEX_NAME = 'uk_pilot_batch_no');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_pilot_batch ADD UNIQUE KEY uk_pilot_batch_no (tenant_id, batch_no)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_pilot_batch' AND INDEX_NAME = 'uk_pilot_batch_no'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_project.uk_project_code
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_project DROP INDEX uk_project_code',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project' AND INDEX_NAME = 'uk_project_code');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_project ADD UNIQUE KEY uk_project_code (tenant_id, project_code)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project' AND INDEX_NAME = 'uk_project_code'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_project_candidate.uk_candidate_code
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_project_candidate DROP INDEX uk_candidate_code',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_candidate' AND INDEX_NAME = 'uk_candidate_code');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_project_candidate ADD UNIQUE KEY uk_candidate_code (tenant_id, project_code)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_candidate' AND INDEX_NAME = 'uk_candidate_code'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_quality_sample.uk_sample_no
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_quality_sample DROP INDEX uk_sample_no',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_quality_sample' AND INDEX_NAME = 'uk_sample_no');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_quality_sample ADD UNIQUE KEY uk_sample_no (tenant_id, sample_no)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_quality_sample' AND INDEX_NAME = 'uk_sample_no'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rag_eval_batch.uk_rag_batch_no
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_rag_eval_batch DROP INDEX uk_rag_batch_no',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rag_eval_batch' AND INDEX_NAME = 'uk_rag_batch_no');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rag_eval_batch ADD UNIQUE KEY uk_rag_batch_no (tenant_id, batch_no)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rag_eval_batch' AND INDEX_NAME = 'uk_rag_batch_no'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_report_template.uk_tpl_name
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_report_template DROP INDEX uk_tpl_name',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_report_template' AND INDEX_NAME = 'uk_tpl_name');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_report_template ADD UNIQUE KEY uk_tpl_name (tenant_id, name)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_report_template' AND INDEX_NAME = 'uk_tpl_name'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rule.uk_rule_code
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_rule DROP INDEX uk_rule_code',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule' AND INDEX_NAME = 'uk_rule_code');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule ADD UNIQUE KEY uk_rule_code (tenant_id, code)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule' AND INDEX_NAME = 'uk_rule_code'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_rule_conclusion_elem.uk_conclusion_elem
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_rule_conclusion_elem DROP INDEX uk_conclusion_elem',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule_conclusion_elem' AND INDEX_NAME = 'uk_conclusion_elem');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_rule_conclusion_elem ADD UNIQUE KEY uk_conclusion_elem (tenant_id, scope, code)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_rule_conclusion_elem' AND INDEX_NAME = 'uk_conclusion_elem'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_sensitive_word.uk_sensitive_word
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_sensitive_word DROP INDEX uk_sensitive_word',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sensitive_word' AND INDEX_NAME = 'uk_sensitive_word');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_sensitive_word ADD UNIQUE KEY uk_sensitive_word (tenant_id, word)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sensitive_word' AND INDEX_NAME = 'uk_sensitive_word'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_sync_cursor.uk_sync_cursor
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_sync_cursor DROP INDEX uk_sync_cursor',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sync_cursor' AND INDEX_NAME = 'uk_sync_cursor');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_sync_cursor ADD UNIQUE KEY uk_sync_cursor (tenant_id, biz_type)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sync_cursor' AND INDEX_NAME = 'uk_sync_cursor'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_sync_log.uk_sync_batch
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_sync_log DROP INDEX uk_sync_batch',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sync_log' AND INDEX_NAME = 'uk_sync_batch');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_sync_log ADD UNIQUE KEY uk_sync_batch (tenant_id, batch_no)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_sync_log' AND INDEX_NAME = 'uk_sync_batch'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_workflow.uk_workflow_name
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_workflow DROP INDEX uk_workflow_name',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow' AND INDEX_NAME = 'uk_workflow_name');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_workflow ADD UNIQUE KEY uk_workflow_name (tenant_id, name)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow' AND INDEX_NAME = 'uk_workflow_name'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- biz_workflow_run.uk_workflow_run_no
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE biz_workflow_run DROP INDEX uk_workflow_run_no',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow_run' AND INDEX_NAME = 'uk_workflow_run_no');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_workflow_run ADD UNIQUE KEY uk_workflow_run_no (tenant_id, run_no)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow_run' AND INDEX_NAME = 'uk_workflow_run_no'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- sys_param.uk_param_key
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE sys_param DROP INDEX uk_param_key',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_param' AND INDEX_NAME = 'uk_param_key');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE sys_param ADD UNIQUE KEY uk_param_key (tenant_id, param_key)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_param' AND INDEX_NAME = 'uk_param_key'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- sys_dict_type.uk_dict_type_code
SET @ddl := (SELECT IF(COUNT(*) > 0 AND
        MIN(CASE WHEN SEQ_IN_INDEX = 1 AND COLUMN_NAME = 'tenant_id' THEN 1 ELSE 0 END) = 0,
        'ALTER TABLE sys_dict_type DROP INDEX uk_dict_type_code',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_dict_type' AND INDEX_NAME = 'uk_dict_type_code');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE sys_dict_type ADD UNIQUE KEY uk_dict_type_code (tenant_id, code)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_dict_type' AND INDEX_NAME = 'uk_dict_type_code'
      AND COLUMN_NAME = 'tenant_id' AND SEQ_IN_INDEX = 1);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 6. 租户管理菜单与按钮权限点（授予系统管理员）
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5010, 50, '租户管理', 'C', '/system/tenant', 'system/tenant', 'system:tenant:list', NULL, 10, 1, 1),
(5011, 5010, '新建租户', 'B', NULL, NULL, 'system:tenant:create', NULL, 1, 0, 1),
(5012, 5010, '修改租户', 'B', NULL, NULL, 'system:tenant:update', NULL, 2, 0, 1),
(5013, 5010, '切换租户', 'B', NULL, NULL, 'system:tenant:switch', NULL, 3, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 5010), (1, 5011), (1, 5012), (1, 5013);
