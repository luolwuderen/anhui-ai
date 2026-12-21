-- ============================================================
-- V6 任务执行监控：执行轮次、轮次项目结果、执行枚举字典与操作权限
-- 说明：脚本可重复执行，避免迁移中断后残留数据造成冲突
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_task_run (
    id                 BIGINT      NOT NULL AUTO_INCREMENT,
    task_id            BIGINT      NOT NULL COMMENT '任务ID',
    round_no           INT         NOT NULL COMMENT '执行轮次',
    status             VARCHAR(20) NOT NULL DEFAULT 'RUNNING' COMMENT '轮次状态 RUNNING/COMPLETED/INTERRUPTED',
    total_count        INT         NOT NULL DEFAULT 0 COMMENT '本轮项目数',
    pass_count         INT         NOT NULL DEFAULT 0 COMMENT '建议通过数',
    fail_count         INT         NOT NULL DEFAULT 0 COMMENT '建议不通过数',
    insufficient_count INT         NOT NULL DEFAULT 0 COMMENT '依据不足数',
    start_time         DATETIME             DEFAULT NULL COMMENT '开始时间',
    end_time           DATETIME             DEFAULT NULL COMMENT '结束时间',
    create_time        DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_run_task_round (task_id, round_no),
    KEY idx_run_task (task_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '任务执行轮次';

CREATE TABLE IF NOT EXISTS biz_task_run_project (
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    run_id        BIGINT      NOT NULL COMMENT '轮次ID',
    task_id       BIGINT      NOT NULL COMMENT '任务ID',
    project_id    BIGINT      NOT NULL COMMENT '项目ID',
    status        VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '项目执行状态 PENDING/RUNNING/PASS/FAIL/INSUFFICIENT',
    progress      INT         NOT NULL DEFAULT 0 COMMENT '执行进度（百分比）',
    review_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '人工复核状态 PENDING/DOING/DONE',
    start_time    DATETIME             DEFAULT NULL,
    end_time      DATETIME             DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_run_project (run_id, project_id),
    KEY idx_rp_run (run_id),
    KEY idx_rp_task (task_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '任务轮次项目执行结果';

-- 页面枚举字典
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('task_exec_status', '任务执行状态', 1),
('task_audit_result', '单项目审核结果', 1),
('task_review_status', '人工复核状态', 1);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'task_exec_status', 'NOT_STARTED', '未执行', 1, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'task_exec_status' AND code = 'NOT_STARTED');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'task_exec_status', 'RUNNING', '执行中', 2, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'task_exec_status' AND code = 'RUNNING');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'task_exec_status', 'INTERRUPTED', '执行中断', 3, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'task_exec_status' AND code = 'INTERRUPTED');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'task_exec_status', 'COMPLETED', '执行完成', 4, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'task_exec_status' AND code = 'COMPLETED');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'task_audit_result', 'PASS', '建议通过', 1, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'task_audit_result' AND code = 'PASS');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'task_audit_result', 'FAIL', '建议不通过', 2, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'task_audit_result' AND code = 'FAIL');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'task_audit_result', 'INSUFFICIENT', '依据不足', 3, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'task_audit_result' AND code = 'INSUFFICIENT');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'task_review_status', 'PENDING', '未复核', 1, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'task_review_status' AND code = 'PENDING');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'task_review_status', 'DOING', '复核中', 2, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'task_review_status' AND code = 'DOING');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'task_review_status', 'DONE', '已复核', 3, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'task_review_status' AND code = 'DONE');

-- 执行监控按钮权限（挂在「执行任务列表」菜单下）
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5301, 13, '执行任务', 'B', NULL, NULL, 'exec:run', NULL, 1, 0, 1),
(5302, 13, '终止执行', 'B', NULL, NULL, 'exec:stop', NULL, 2, 0, 1);

-- 四类角色均可见并操作执行监控（数据范围沿用角色 data_scope）
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 12), (1, 13), (1, 5301), (1, 5302),
(2, 12), (2, 13), (2, 5301), (2, 5302),
(3, 12), (3, 13), (3, 5301), (3, 5302),
(4, 12), (4, 13), (4, 5301), (4, 5302);

-- ============================================================
-- 演示数据：已发布待执行 / 已发布已完成 / 已停用已完成
-- 不写死任务ID，按任务名称关联项目与执行轮次
-- ============================================================
INSERT INTO biz_task (name, batch, exec_mode, publish_status, exec_status, project_count, exec_round, dept_id, create_by, remark, config_json)
SELECT '2026年第3批次在建项目评审', '发行申报·2026年第3批次', 'AUTO', 'PUBLISHED', 'NOT_STARTED', 3, NULL, 2, 1, '演示任务：已发布待执行', '{"flow":"STANDARD"}' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_task WHERE name = '2026年第3批次在建项目评审');
INSERT INTO biz_task (name, batch, exec_mode, publish_status, exec_status, project_count, exec_round, dept_id, create_by, remark, config_json)
SELECT '2026年首批自审自发试点项目评审', '发行申报·2026年第4批次', 'MANUAL', 'PUBLISHED', 'COMPLETED', 4, '第2轮（已执行）', 2, 1, '演示任务：已完成两轮', '{"flow":"STANDARD"}' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_task WHERE name = '2026年首批自审自发试点项目评审');
INSERT INTO biz_task (name, batch, exec_mode, publish_status, exec_status, project_count, exec_round, dept_id, create_by, remark, config_json)
SELECT '2026年第2批次新申报项目评审', '需求申报·2026年第3批次', 'AUTO', 'DISABLED', 'COMPLETED', 2, '第1轮（已执行）', 2, 1, '演示任务：已停用', '{"flow":"SIMPLE"}' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_task WHERE name = '2026年第2批次新申报项目评审');

INSERT IGNORE INTO biz_task_project (task_id, project_id)
SELECT t.id, p.id FROM biz_task t JOIN biz_project p
  ON p.project_code IN ('3401002026001', '3401002026002', '3401002026003')
WHERE t.name = '2026年第3批次在建项目评审';
INSERT IGNORE INTO biz_task_project (task_id, project_id)
SELECT t.id, p.id FROM biz_task t JOIN biz_project p
  ON p.project_code IN ('3401002026004', '3401002026005', '3401002026006', '3401002026007')
WHERE t.name = '2026年首批自审自发试点项目评审';
INSERT IGNORE INTO biz_task_project (task_id, project_id)
SELECT t.id, p.id FROM biz_task t JOIN biz_project p
  ON p.project_code IN ('3401002026001', '3401002026005')
WHERE t.name = '2026年第2批次新申报项目评审';

INSERT IGNORE INTO biz_task_run (task_id, round_no, status, total_count, pass_count, fail_count, insufficient_count, start_time, end_time)
SELECT id, 1, 'COMPLETED', 4, 3, 1, 0, '2026-12-05 09:10:00', '2026-12-05 09:12:30'
FROM biz_task WHERE name = '2026年首批自审自发试点项目评审';
INSERT IGNORE INTO biz_task_run (task_id, round_no, status, total_count, pass_count, fail_count, insufficient_count, start_time, end_time)
SELECT id, 2, 'COMPLETED', 4, 2, 1, 1, '2026-12-10 14:00:00', '2026-12-10 14:03:10'
FROM biz_task WHERE name = '2026年首批自审自发试点项目评审';
INSERT IGNORE INTO biz_task_run (task_id, round_no, status, total_count, pass_count, fail_count, insufficient_count, start_time, end_time)
SELECT id, 1, 'COMPLETED', 2, 1, 1, 0, '2026-11-16 17:50:00', '2026-11-16 17:52:00'
FROM biz_task WHERE name = '2026年第2批次新申报项目评审';

INSERT IGNORE INTO biz_task_run_project (run_id, task_id, project_id, status, progress, review_status, start_time, end_time)
SELECT r.id, t.id, p.id,
       CASE p.project_code WHEN '3401002026004' THEN 'PASS' WHEN '3401002026005' THEN 'FAIL'
                           WHEN '3401002026006' THEN 'PASS' ELSE 'INSUFFICIENT' END,
       100, 'DONE', '2026-12-05 09:10:00', '2026-12-05 09:12:00'
FROM biz_task t
JOIN biz_task_run r ON r.task_id = t.id AND r.round_no = 1
JOIN biz_project p ON p.project_code IN ('3401002026004', '3401002026005', '3401002026006', '3401002026007')
WHERE t.name = '2026年首批自审自发试点项目评审';

INSERT IGNORE INTO biz_task_run_project (run_id, task_id, project_id, status, progress, review_status, start_time, end_time)
SELECT r.id, t.id, p.id,
       CASE p.project_code WHEN '3401002026004' THEN 'PASS' WHEN '3401002026005' THEN 'INSUFFICIENT'
                           WHEN '3401002026006' THEN 'FAIL' ELSE 'PASS' END,
       100,
       CASE p.project_code WHEN '3401002026004' THEN 'PENDING' WHEN '3401002026005' THEN 'DOING'
                           WHEN '3401002026006' THEN 'DONE' ELSE 'PENDING' END,
       '2026-12-10 14:00:00', '2026-12-10 14:03:00'
FROM biz_task t
JOIN biz_task_run r ON r.task_id = t.id AND r.round_no = 2
JOIN biz_project p ON p.project_code IN ('3401002026004', '3401002026005', '3401002026006', '3401002026007')
WHERE t.name = '2026年首批自审自发试点项目评审';

INSERT IGNORE INTO biz_task_run_project (run_id, task_id, project_id, status, progress, review_status, start_time, end_time)
SELECT r.id, t.id, p.id,
       CASE p.project_code WHEN '3401002026001' THEN 'PASS' ELSE 'FAIL' END,
       100,
       CASE p.project_code WHEN '3401002026001' THEN 'DONE' ELSE 'PENDING' END,
       '2026-11-16 17:50:00', '2026-11-16 17:52:00'
FROM biz_task t
JOIN biz_task_run r ON r.task_id = t.id AND r.round_no = 1
JOIN biz_project p ON p.project_code IN ('3401002026001', '3401002026005')
WHERE t.name = '2026年第2批次新申报项目评审';
