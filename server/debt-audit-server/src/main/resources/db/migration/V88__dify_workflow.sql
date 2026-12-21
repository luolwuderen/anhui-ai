-- ============================================================
-- V88 Dify 工作流编排接入
-- 1) 新增 biz_workflow_dify_run：Dify 侧执行落库（运行状态、入参、出参、逐节点结果、耗时、token）
-- 2) 参数落 sys_param（category=WORKFLOW）：Dify 控制台 / API 地址、应用与密钥、超时
-- 3) 注册参数分类字典「工作流编排」
-- 4) 新增菜单「流程编排（Dify）」，复用 workflow:design / workflow:run 权限点
-- 说明：建表用 IF NOT EXISTS，参数用 INSERT IGNORE，菜单按 path 判重，脚本可重复执行
-- ============================================================

CREATE TABLE IF NOT EXISTS `biz_workflow_dify_run` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `run_no` varchar(64) NOT NULL COMMENT '本系统运行编号',
  `workflow_id` bigint DEFAULT NULL COMMENT '本地流程ID，未绑定流程时为空',
  `app_id` varchar(64) NOT NULL COMMENT 'Dify 应用ID',
  `task_id` varchar(64) DEFAULT NULL COMMENT 'Dify task_id',
  `dify_run_id` varchar(64) DEFAULT NULL COMMENT 'Dify workflow_run_id',
  `response_mode` varchar(16) NOT NULL DEFAULT 'blocking' COMMENT '调用模式 blocking/streaming',
  `status` varchar(24) NOT NULL COMMENT '执行状态 RUNNING/SUCCEEDED/FAILED/STOPPED',
  `inputs_json` text COMMENT '入参 JSON',
  `outputs_json` mediumtext COMMENT '出参 JSON',
  `steps_json` mediumtext COMMENT 'Dify 逐节点执行结果 JSON',
  `error_message` varchar(1000) DEFAULT NULL COMMENT '失败原因',
  `elapsed_ms` bigint DEFAULT NULL COMMENT 'Dify 侧耗时毫秒',
  `total_tokens` bigint DEFAULT NULL COMMENT '总 token 数',
  `total_steps` int DEFAULT NULL COMMENT '节点执行次数',
  `operator` varchar(64) DEFAULT NULL COMMENT '发起人',
  `tenant_id` bigint NOT NULL DEFAULT '1' COMMENT '所属租户',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dify_run_no` (`tenant_id`,`run_no`),
  KEY `idx_dify_run_workflow` (`workflow_id`,`create_time`),
  KEY `idx_dify_run_app` (`app_id`,`create_time`),
  KEY `idx_dify_run_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Dify 工作流执行记录';

INSERT INTO `sys_dict_item` (`type_code`, `code`, `name`, `sort`, `status`, `remark`)
SELECT 'param_category', 'WORKFLOW', '工作流编排', 7, 1, 'orange' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_item` WHERE `type_code` = 'param_category' AND `code` = 'WORKFLOW');

INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('dify.enabled', '启用 Dify 工作流编排', 'false', 'false', 'SWITCH', 'WORKFLOW', '开启后流程编排页优先使用 Dify，关闭时回落到本地引擎'),
('dify.console.base-url', 'Dify 控制台地址', '', '', 'TEXT', 'WORKFLOW', '浏览器访问的 Dify 地址，用于嵌入编排页，例如 http://127.0.0.1:8088'),
('dify.api.base-url', 'Dify API 地址', '', '', 'TEXT', 'WORKFLOW', '后端调用地址，含 /v1，例如 http://127.0.0.1:8088/v1'),
('dify.app.id', 'Dify 工作流应用ID', '', '', 'TEXT', 'WORKFLOW', 'Dify 工作流应用（workflow）的应用ID，嵌入与运行均使用该应用'),
('dify.api.key', 'Dify 应用密钥', '', '', 'TEXT', 'WORKFLOW', 'Dify 应用 API Key（app- 前缀），仅后端使用，接口不回传明文'),
('dify.user', 'Dify 调用标识', 'debt-audit', 'debt-audit', 'TEXT', 'WORKFLOW', '调用 Dify 时传递的 user 标识，用于区分来源'),
('dify.timeout.seconds', 'Dify 调用超时（秒）', '120', '120', 'NUMBER', 'WORKFLOW', '单次运行等待上限，取值 5—600');

INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status)
SELECT 19310, 14, '流程编排（Dify）', 'C', '/workflow/dify', 'workflow/dify', 'workflow:design', NULL, 2, 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE path = '/workflow/dify');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT 1, id FROM sys_menu WHERE path = '/workflow/dify';
