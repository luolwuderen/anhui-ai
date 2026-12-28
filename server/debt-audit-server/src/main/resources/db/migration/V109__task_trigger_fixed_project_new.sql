-- ============================================================
-- V109：任务触发事件固定为“新项目入库”
-- 1. 存量任务 configJson.trigger 统一为 PROJECT_NEW；
-- 2. 自动执行卡片说明由“批次数据就绪即触发”改为“新项目入库即触发”；
-- 3. task_trigger_event 字典保留历史事件文案，供历史触发记录展示，不再作为页面可选项。
-- 可重复执行。
-- ============================================================

UPDATE biz_task
SET config_json = JSON_SET(config_json, '$.trigger', 'PROJECT_NEW')
WHERE config_json IS NOT NULL
  AND JSON_VALID(config_json)
  AND JSON_TYPE(config_json) = 'OBJECT'
  AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(config_json, '$.trigger')), '') <> 'PROJECT_NEW';

UPDATE sys_dict_item
SET remark = '新项目入库即触发'
WHERE type_code = 'task_exec_mode'
  AND code = 'AUTO'
  AND (remark IS NULL OR remark <> '新项目入库即触发');
