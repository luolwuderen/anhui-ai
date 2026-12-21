-- ============================================================
-- V84 任务触发链路接入工作流
-- 1) biz_task 绑定执行工作流（为空走内置执行器，保持既有行为）
-- 2) biz_task_run 关联工作流运行编号、记录执行引擎与失败原因
-- 3) biz_workflow_run 增加业务绑定（业务类型 + 业务主键），用于终态回写业务状态
-- 4) 补充触发类型字典「定时触发」与任务调度参数
-- 说明：ADD COLUMN 用 information_schema 判断后动态执行，字典与参数按业务键判重，脚本可重复执行
-- ============================================================

-- 1. 任务绑定工作流
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_task ADD COLUMN workflow_id BIGINT NULL COMMENT ''执行工作流ID，为空时使用内置执行器''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task' AND COLUMN_NAME = 'workflow_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. 执行轮次关联工作流运行
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_task_run ADD COLUMN workflow_run_id BIGINT NULL COMMENT ''对应工作流运行ID''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task_run' AND COLUMN_NAME = 'workflow_run_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_task_run ADD COLUMN engine VARCHAR(16) NULL COMMENT ''执行引擎：WORKFLOW 工作流 / BUILTIN 内置''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task_run' AND COLUMN_NAME = 'engine');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_task_run ADD COLUMN error_message VARCHAR(500) NULL COMMENT ''执行失败原因''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_task_run' AND COLUMN_NAME = 'error_message');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3. 工作流运行业务绑定：由任务执行发起的运行回写业务状态
SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_workflow_run ADD COLUMN biz_type VARCHAR(32) NULL COMMENT ''业务类型：TASK_RUN 任务执行轮次''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow_run' AND COLUMN_NAME = 'biz_type');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
        'ALTER TABLE biz_workflow_run ADD COLUMN biz_id BIGINT NULL COMMENT ''业务主键，随 biz_type 解释''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_workflow_run' AND COLUMN_NAME = 'biz_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 4. 触发类型补充「定时触发」，与已有 手动试运行 / 任务触发 / 调试运行 并列
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_trigger_type', 'SCHEDULE', '定时触发', 3, 1, 'orange' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item
                  WHERE type_code = 'workflow_trigger_type' AND code = 'SCHEDULE');

-- 5. 任务调度参数分类与开关
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'param_category', 'TASK', '任务调度', 6, 1, 'blue' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item
                  WHERE type_code = 'param_category' AND code = 'TASK');

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark, tenant_id)
SELECT 'task.schedule.enabled', '启用任务定时触发', 'false', 'false', 'SWITCH', 'TASK',
       'true 启用，false 关闭；启用后按 cron 扫描定时执行任务并提交工作流', 1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_param WHERE tenant_id = 1 AND param_key = 'task.schedule.enabled');

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark, tenant_id)
SELECT 'task.schedule.cron', '任务扫描表达式', '0 * * * * ?', '0 * * * * ?', 'TEXT', 'TASK',
       'Spring cron，默认每分钟扫描一次定时执行任务', 1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_param WHERE tenant_id = 1 AND param_key = 'task.schedule.cron');
