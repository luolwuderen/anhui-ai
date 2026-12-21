-- ============================================================
-- V45 审计工作台增强：核查阈值参数（需求 3.8（4）深化）
-- 说明：夜间时段、高频判定与失败率预警线由参数统一配置，脚本可重复执行
-- ============================================================

INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('audit.night.start', '夜间时段起始小时', '22', '22', 'NUMBER', 'API', '审计工作台夜间操作统计起始小时，取值 0-23'),
('audit.night.end', '夜间时段结束小时', '6', '6', 'NUMBER', 'API', '审计工作台夜间操作统计结束小时，取值 0-23'),
('audit.frequent.factor', '高频操作人均倍数', '2', '2', 'NUMBER', 'API', '高频操作人判定：操作次数达到人均的倍数'),
('audit.frequent.min', '高频操作最少次数', '3', '3', 'NUMBER', 'API', '高频操作人判定的最少操作次数'),
('audit.fail.rate', '失败率预警线（%）', '20', '20', 'NUMBER', 'API', '审计摘要报告失败率预警线，超过标记风险');
