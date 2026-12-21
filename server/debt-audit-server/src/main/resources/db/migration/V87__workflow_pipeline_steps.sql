-- ============================================================
-- V87 有序步骤编排：步骤、版本快照、节点执行轨迹
-- 1) biz_workflow 增加编排模式、发布版本号与发布时间
-- 2) 新增 biz_workflow_step：有序步骤（节点编码、顺序、启用条件、失败策略、画布坐标、节点配置）
-- 3) 新增 biz_workflow_version：发布快照与版本号，支持按版本回滚
-- 4) 新增 biz_workflow_node_log：每次运行的逐步骤执行轨迹（状态、输入输出摘要、错误、耗时）
-- 5) 字典补充步骤失败策略与编排模式
-- 说明：建表用 IF NOT EXISTS，加列/加字典前查 information_schema 与字典表，脚本可重复执行
-- ============================================================

CREATE TABLE IF NOT EXISTS `biz_workflow_step` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `workflow_id` bigint NOT NULL COMMENT '流程ID',
  `node_code` varchar(32) NOT NULL COMMENT '节点编码（注册节点类型）',
  `node_name` varchar(120) DEFAULT NULL COMMENT '节点名称',
  `step_order` int NOT NULL DEFAULT '10' COMMENT '执行顺序（越小越先执行）',
  `enabled_when` varchar(200) DEFAULT NULL COMMENT '启用条件表达式，为空表示始终执行',
  `policy` varchar(16) DEFAULT NULL COMMENT '失败策略 FAIL_FAST/SKIP/RETRY，为空取节点默认值',
  `config_json` text COMMENT '节点配置 JSON',
  `layout_x` int DEFAULT NULL COMMENT '画布横坐标',
  `layout_y` int DEFAULT NULL COMMENT '画布纵坐标',
  `tenant_id` bigint NOT NULL DEFAULT '1' COMMENT '所属租户',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_workflow_step_node` (`workflow_id`,`node_code`),
  KEY `idx_workflow_step_order` (`workflow_id`,`step_order`),
  KEY `idx_workflow_step_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='工作流有序步骤';

CREATE TABLE IF NOT EXISTS `biz_workflow_version` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `workflow_id` bigint NOT NULL COMMENT '流程ID',
  `version_no` int NOT NULL COMMENT '发布版本号（按流程单调递增）',
  `snapshot_json` mediumtext NOT NULL COMMENT '发布快照（编排模式、定义、步骤）',
  `operator` varchar(64) DEFAULT NULL COMMENT '操作人',
  `remark` varchar(255) DEFAULT NULL COMMENT '发布说明',
  `tenant_id` bigint NOT NULL DEFAULT '1' COMMENT '所属租户',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_workflow_version` (`workflow_id`,`version_no`),
  KEY `idx_workflow_version_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='工作流发布版本快照';

CREATE TABLE IF NOT EXISTS `biz_workflow_node_log` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `run_id` bigint NOT NULL COMMENT '运行记录ID',
  `trace_id` varchar(64) DEFAULT NULL COMMENT '运行编号',
  `workflow_id` bigint DEFAULT NULL COMMENT '流程ID',
  `node_code` varchar(32) NOT NULL COMMENT '节点编码',
  `node_name` varchar(120) DEFAULT NULL COMMENT '节点名称',
  `step_order` int NOT NULL DEFAULT '0' COMMENT '执行顺序',
  `status` varchar(16) NOT NULL COMMENT '执行状态 SUCCESS/FAILED/SKIPPED',
  `input_summary` text COMMENT '入参摘要（JSON，超长截断）',
  `output_summary` text COMMENT '出参摘要（JSON，超长截断）',
  `error_message` varchar(500) DEFAULT NULL COMMENT '失败或跳过原因',
  `duration_ms` bigint DEFAULT NULL COMMENT '耗时毫秒',
  `start_time` datetime DEFAULT NULL COMMENT '开始时间',
  `tenant_id` bigint NOT NULL DEFAULT '1' COMMENT '所属租户',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_node_log_run` (`run_id`,`step_order`),
  KEY `idx_node_log_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='工作流节点执行轨迹';

-- biz_workflow 增列：编排模式、发布版本号、发布时间与发布人
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_workflow ADD COLUMN pipeline_mode VARCHAR(16) NOT NULL DEFAULT ''DAG'' COMMENT ''编排模式 DAG/STEP''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow' AND COLUMN_NAME = 'pipeline_mode');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_workflow ADD COLUMN version_no INT NOT NULL DEFAULT 0 COMMENT ''已发布版本号，0 表示未发布''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow' AND COLUMN_NAME = 'version_no');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_workflow ADD COLUMN published_at DATETIME DEFAULT NULL COMMENT ''最近发布时间''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow' AND COLUMN_NAME = 'published_at');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_workflow ADD COLUMN published_by VARCHAR(64) DEFAULT NULL COMMENT ''最近发布人''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow' AND COLUMN_NAME = 'published_by');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 字典：步骤失败策略与编排模式
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('workflow_node_policy', '工作流步骤失败策略', 1),
('workflow_pipeline_mode', '工作流编排模式', 1);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_node_policy', 'FAIL_FAST', '失败即终止', 1, 1, 'red' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_node_policy' AND code = 'FAIL_FAST');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_node_policy', 'SKIP', '失败跳过', 2, 1, 'gray' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_node_policy' AND code = 'SKIP');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_node_policy', 'RETRY', '重试后跳过', 3, 1, 'orange' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_node_policy' AND code = 'RETRY');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_pipeline_mode', 'DAG', '图形编排', 1, 1, 'blue' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_pipeline_mode' AND code = 'DAG');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_pipeline_mode', 'STEP', '有序步骤编排', 2, 1, 'green' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_pipeline_mode' AND code = 'STEP');
