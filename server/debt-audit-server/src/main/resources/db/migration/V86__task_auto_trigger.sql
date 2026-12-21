-- ============================================================
-- V86 任务自动触发（AUTO）事件接入
-- 1) 新增任务触发派发表：记录事件来源、延迟与投递状态，支持延迟触发、失败重试与幂等去重
-- 2) 新增事件派发参数：开关与扫描表达式
-- 说明：建表用 IF NOT EXISTS，参数按业务键判重，脚本可重复执行
-- ============================================================

CREATE TABLE IF NOT EXISTS `biz_task_trigger` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `task_id` bigint NOT NULL COMMENT '任务ID',
  `trigger_event` varchar(32) NOT NULL COMMENT '触发事件 BATCH_READY/PROJECT_NEW',
  `event_key` varchar(64) NOT NULL COMMENT '事件去重键（抽取批次号）',
  `event_batch` varchar(64) DEFAULT NULL COMMENT '事件批次说明',
  `delay_minutes` int NOT NULL DEFAULT '0' COMMENT '延迟分钟数',
  `due_time` datetime NOT NULL COMMENT '计划触发时间',
  `status` varchar(16) NOT NULL DEFAULT 'PENDING' COMMENT '状态 PENDING/FIRING/DONE/FAILED/CANCELLED',
  `attempts` int NOT NULL DEFAULT '0' COMMENT '已尝试次数',
  `run_id` bigint DEFAULT NULL COMMENT '触发产生的执行轮次ID',
  `message` varchar(500) DEFAULT NULL COMMENT '失败或取消原因',
  `fire_time` datetime DEFAULT NULL COMMENT '实际触发时间',
  `tenant_id` bigint NOT NULL DEFAULT '1' COMMENT '所属租户',
  `create_time` datetime NOT NULL COMMENT '创建时间',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_trigger` (`task_id`,`trigger_event`,`event_key`),
  KEY `idx_trigger_due` (`status`,`due_time`),
  KEY `idx_trigger_task` (`task_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务自动触发派发记录';

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark, tenant_id)
SELECT 'task.event.enabled', '启用任务事件触发', 'true', 'true', 'SWITCH', 'TASK',
       'true 启用：批次数据就绪后按任务配置的触发事件与延迟派发执行', 1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_param WHERE tenant_id = 1 AND param_key = 'task.event.enabled');

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark, tenant_id)
SELECT 'task.event.retry-minutes', '事件触发失败重试间隔', '10', '10', 'NUMBER', 'TASK',
       '事件触发失败后按任务重试策略（1 次 / 2 次）间隔该分钟数再次派发', 1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_param WHERE tenant_id = 1 AND param_key = 'task.event.retry-minutes');
