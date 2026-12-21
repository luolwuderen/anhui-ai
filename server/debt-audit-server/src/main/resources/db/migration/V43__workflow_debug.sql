-- ============================================================
-- V43 节点调试与断点：运行记录补充调试快照字段，新增暂停状态与调试触发方式
-- ============================================================

ALTER TABLE biz_workflow_run
    ADD COLUMN breakpoints_json   MEDIUMTEXT NULL COMMENT '断点节点集合 JSON',
    ADD COLUMN debug_state_json   MEDIUMTEXT NULL COMMENT '暂停时可恢复的调试状态',
    ADD COLUMN definition_json    MEDIUMTEXT NULL COMMENT '调试使用的流程定义快照',
    ADD COLUMN pending_node_id    VARCHAR(64) NULL COMMENT '暂停待执行的节点ID',
    ADD COLUMN paused             TINYINT NOT NULL DEFAULT 0 COMMENT '是否暂停 0否 1是';

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_run_status', 'PAUSED', '已暂停', 4, 1, 'blue' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_run_status' AND code = 'PAUSED');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'workflow_trigger_type', 'DEBUG', '调试运行', 3, 1, 'purple' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'workflow_trigger_type' AND code = 'DEBUG');
