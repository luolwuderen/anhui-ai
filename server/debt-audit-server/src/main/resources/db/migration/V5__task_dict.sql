-- ============================================================
-- V5 任务页面枚举字典：发布状态、执行方式、评审流程与执行策略等
-- ============================================================

INSERT INTO sys_dict_type (code, name, status) VALUES
('task_publish_status', '任务发布状态', 1),
('task_exec_mode', '任务执行方式', 1),
('review_flow', '评审流程', 1),
('task_trigger_event', '任务触发事件', 1),
('task_trigger_delay', '任务触发延迟', 1),
('task_retry_policy', '任务失败重试策略', 1),
('task_exec_freq', '任务执行频率', 1),
('task_exec_weekday', '任务执行日（周）', 1),
('task_exec_monthday', '任务执行日（月）', 1),
('task_miss_policy', '任务错过执行策略', 1);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark) VALUES
('task_publish_status', 'DRAFT', '草稿', 1, 1, NULL),
('task_publish_status', 'PUBLISHED', '已发布', 2, 1, NULL),
('task_publish_status', 'DISABLED', '已停用', 3, 1, NULL),
('task_exec_mode', 'AUTO', '自动执行', 1, 1, '批次数据就绪即触发'),
('task_exec_mode', 'TIMER', '定时执行', 2, 1, '按固定周期自动运行'),
('task_exec_mode', 'MANUAL', '手动执行', 3, 1, '仅保存配置，人工发起'),
('review_flow', 'STANDARD', '标准评审流程（默认）', 1, 1, NULL),
('review_flow', 'SIMPLE', '简化流程', 2, 1, NULL),
('task_trigger_event', 'BATCH_READY', '批次数据就绪（推荐）', 1, 1, NULL),
('task_trigger_event', 'PROJECT_NEW', '新项目入库', 2, 1, NULL),
('task_trigger_event', 'MATERIAL_READY', '申报材料补齐', 3, 1, NULL),
('task_trigger_delay', 'IMMEDIATE', '立即触发', 1, 1, NULL),
('task_trigger_delay', 'DELAY_5', '延迟 5 分钟（等材料落定）', 2, 1, NULL),
('task_trigger_delay', 'DELAY_30', '延迟 30 分钟', 3, 1, NULL),
('task_retry_policy', 'NONE', '不重试', 1, 1, NULL),
('task_retry_policy', 'ONCE', '1 次（间隔 10 分钟）', 2, 1, NULL),
('task_retry_policy', 'TWICE', '2 次（间隔 30 分钟）', 3, 1, NULL),
('task_exec_freq', 'DAILY', '每日', 1, 1, NULL),
('task_exec_freq', 'WEEKLY', '每周', 2, 1, NULL),
('task_exec_freq', 'MONTHLY', '每月', 3, 1, NULL),
('task_exec_freq', 'CRON', '自定义（Cron）', 4, 1, NULL),
('task_exec_weekday', 'MON', '每周一', 1, 1, NULL),
('task_exec_weekday', 'TUE', '每周二', 2, 1, NULL),
('task_exec_weekday', 'WED', '每周三', 3, 1, NULL),
('task_exec_weekday', 'THU', '每周四', 4, 1, NULL),
('task_exec_weekday', 'FRI', '每周五', 5, 1, NULL),
('task_exec_monthday', 'DAY1', '每月 1 日', 1, 1, NULL),
('task_exec_monthday', 'DAY5', '每月 5 日', 2, 1, NULL),
('task_exec_monthday', 'DAY15', '每月 15 日', 3, 1, NULL),
('task_exec_monthday', 'DAY25', '每月 25 日', 4, 1, NULL),
('task_miss_policy', 'DEFER', '顺延补跑（推荐）', 1, 1, NULL),
('task_miss_policy', 'SKIP', '跳过本次', 2, 1, NULL);
