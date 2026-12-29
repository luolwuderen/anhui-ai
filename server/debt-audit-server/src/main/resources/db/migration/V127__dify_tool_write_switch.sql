-- ============================================================
-- V127 Dify 工具写回开关与操作人
-- dify.tool.write.enabled：写回总开关，默认 false；开启后
--   POST /api/dify/tools/projects/{id}/indicator-values 与
--   POST /api/dify/tools/reviews/projects/{runProjectId}/... 才可用。
-- dify.tool.operator：写回留痕的操作人名称（Dify 侧无登录用户）。
-- 生产可用环境变量 DIFY_TOOL_WRITE_ENABLED / DIFY_TOOL_OPERATOR 覆盖同名参数。
-- 幂等：INSERT IGNORE，可重复执行。
-- ============================================================

INSERT IGNORE INTO sys_param
    (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES
    ('dify.tool.write.enabled', 'Dify 工具写回开关', 'false', 'false', 'BOOL', 'WORKFLOW',
     '控制 Dify 工作流能否写回业务数据；默认关闭，仅只读工具可用。'),
    ('dify.tool.operator', 'Dify 工具写回操作人', 'Dify 工作流', 'Dify 工作流', 'TEXT', 'WORKFLOW',
     '写回指标值与审核结论时的留痕操作人名称，空值回落“Dify 工作流”。');
