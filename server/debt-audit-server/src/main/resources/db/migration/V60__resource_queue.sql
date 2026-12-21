-- ============================================================
-- V60 队列与资源隔离（T11-06）
-- 1. 解析 / 模型 / 规则三类资源队列的并发与排队上限参数
-- 2. 参数落 sys_param（category=AI），系统参数页可改、运行时即时生效
-- 说明：脚本可重复执行；不新增业务表
-- ============================================================

INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('resource.queue.enabled', '启用资源队列隔离', 'true', 'true', 'SWITCH', 'AI', '关闭后解析/模型/规则不再排队限流，直接放行'),
('resource.queue.wait_ms', '资源队列最长等待（毫秒）', '3000', '3000', 'NUMBER', 'AI', '队列满时允许排队等待的时间，取值 0—30000，超时返回 429'),
('resource.queue.parse.concurrency', '解析队列并发上限', '2', '2', 'NUMBER', 'AI', '同时执行的文档解析任务数，取值 1—16'),
('resource.queue.parse.capacity', '解析队列等待上限', '20', '20', 'NUMBER', 'AI', '解析排队的最大任务数，超出直接拒绝，取值 1—500'),
('resource.queue.model.concurrency', '模型队列并发上限', '10', '10', 'NUMBER', 'AI', '同时在途的模型调用数，取值 1—50'),
('resource.queue.model.capacity', '模型队列等待上限', '50', '50', 'NUMBER', 'AI', '模型调用排队的最大请求数，超出直接拒绝，取值 1—500'),
('resource.queue.rule.concurrency', '规则队列并发上限', '4', '4', 'NUMBER', 'AI', '同时执行的规则试算与用例回归数，取值 1—16'),
('resource.queue.rule.capacity', '规则队列等待上限', '30', '30', 'NUMBER', 'AI', '规则任务排队的最大请求数，超出直接拒绝，取值 1—500');
