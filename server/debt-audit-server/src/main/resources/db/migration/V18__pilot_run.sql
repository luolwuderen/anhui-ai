-- ============================================================
-- V18 全链路贯通与试点运行（试点批次 / 试点项目 / 质量抽检）
-- 说明：DDL 一次执行；数据写入均带 NOT EXISTS / INSERT IGNORE，可重复执行
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_pilot_batch (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    batch_no           VARCHAR(64)  NOT NULL COMMENT '试点批次编号',
    name               VARCHAR(160) NOT NULL COMMENT '试点批次名称',
    batch_name         VARCHAR(120)          DEFAULT NULL COMMENT '申报批次',
    task_id            BIGINT       NOT NULL COMMENT '关联任务ID',
    task_name          VARCHAR(200)          DEFAULT NULL COMMENT '任务名称',
    run_id             BIGINT                DEFAULT NULL COMMENT '执行轮次ID',
    status             VARCHAR(20)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/RUNNING/COMPLETED/STOPPED',
    project_count      INT          NOT NULL DEFAULT 0 COMMENT '试点项目数',
    pass_count         INT          NOT NULL DEFAULT 0 COMMENT '通过数',
    fail_count         INT          NOT NULL DEFAULT 0 COMMENT '不通过数',
    insufficient_count INT          NOT NULL DEFAULT 0 COMMENT '依据不足数',
    avg_duration       DECIMAL(10, 1)        DEFAULT NULL COMMENT '单项目平均耗时（秒）',
    p95_duration       INT                   DEFAULT NULL COMMENT 'P95 单项目耗时（秒）',
    max_duration       INT                   DEFAULT NULL COMMENT '最大单项目耗时（秒）',
    throughput         DECIMAL(10, 2)        DEFAULT NULL COMMENT '吞吐（项目/小时）',
    sample_count       INT          NOT NULL DEFAULT 0 COMMENT '抽检结论数',
    consistent_count   INT          NOT NULL DEFAULT 0 COMMENT '抽检一致数',
    consistency_rate   DECIMAL(5, 2)         DEFAULT NULL COMMENT '抽检一致率（%）',
    operator           VARCHAR(64)           DEFAULT NULL COMMENT '试点负责人',
    start_time         DATETIME              DEFAULT NULL COMMENT '启动时间',
    end_time           DATETIME              DEFAULT NULL COMMENT '完成时间',
    remark             VARCHAR(500)          DEFAULT NULL COMMENT '试点说明',
    created_by         BIGINT                DEFAULT NULL COMMENT '创建人ID',
    create_time        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_pilot_batch_no (batch_no),
    KEY idx_pilot_task (task_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '试点运行批次';

CREATE TABLE IF NOT EXISTS biz_pilot_project (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    batch_id       BIGINT       NOT NULL COMMENT '试点批次ID',
    project_id     BIGINT       NOT NULL COMMENT '项目ID',
    project_code   VARCHAR(64)           DEFAULT NULL COMMENT '项目编码',
    project_name   VARCHAR(200)          DEFAULT NULL COMMENT '项目名称',
    unit           VARCHAR(160)          DEFAULT NULL COMMENT '申报单位',
    project_type   VARCHAR(60)           DEFAULT NULL COMMENT '项目类型',
    apply_amount   DECIMAL(18, 2)        DEFAULT NULL COMMENT '本次申请金额（万元）',
    maturity       INT                   DEFAULT NULL COMMENT '材料完整度',
    run_id         BIGINT                DEFAULT NULL COMMENT '执行轮次ID',
    run_project_id BIGINT                DEFAULT NULL COMMENT '轮次项目ID',
    status         VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/PASS/FAIL/INSUFFICIENT',
    risk_level     VARCHAR(20)           DEFAULT NULL COMMENT '风险等级',
    review_status  VARCHAR(20)           DEFAULT NULL COMMENT '复核状态',
    review_result  VARCHAR(20)           DEFAULT NULL COMMENT '复核结论',
    item_total     INT                   DEFAULT NULL COMMENT '审核项总数',
    duration       INT                   DEFAULT NULL COMMENT '单项目耗时（秒）',
    message        VARCHAR(500)          DEFAULT NULL COMMENT '失败/告警信息',
    start_time     DATETIME              DEFAULT NULL COMMENT '开始时间',
    end_time       DATETIME              DEFAULT NULL COMMENT '结束时间',
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_pilot_project (batch_id, project_id),
    KEY idx_pilot_project (batch_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '试点运行项目';

CREATE TABLE IF NOT EXISTS biz_quality_sample (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    sample_no        VARCHAR(64)  NOT NULL COMMENT '抽检编号',
    batch_id         BIGINT       NOT NULL COMMENT '试点批次ID',
    pilot_project_id BIGINT                DEFAULT NULL COMMENT '试点项目ID',
    project_id       BIGINT       NOT NULL COMMENT '项目ID',
    project_code     VARCHAR(64)           DEFAULT NULL COMMENT '项目编码',
    project_name     VARCHAR(200)          DEFAULT NULL COMMENT '项目名称',
    dim              VARCHAR(120)          DEFAULT NULL COMMENT '审核项',
    item_sort        INT                   DEFAULT NULL COMMENT '审核项序号',
    ai_conclusion    VARCHAR(20)           DEFAULT NULL COMMENT 'AI 结论',
    human_conclusion VARCHAR(20)           DEFAULT NULL COMMENT '人工结论',
    consistent       TINYINT               DEFAULT NULL COMMENT '是否一致 1/0',
    sample_type      VARCHAR(20)  NOT NULL DEFAULT 'RANDOM' COMMENT 'RANDOM/RISK/FULL',
    status           VARCHAR(20)  NOT NULL DEFAULT 'DONE' COMMENT 'PENDING/DONE',
    diff_reason      VARCHAR(500)          DEFAULT NULL COMMENT '不一致原因',
    sample_by        VARCHAR(64)           DEFAULT NULL COMMENT '抽检人',
    sample_time      DATETIME              DEFAULT NULL COMMENT '抽检时间',
    reviewer         VARCHAR(64)           DEFAULT NULL COMMENT '复核人',
    review_time      DATETIME              DEFAULT NULL COMMENT '复核时间',
    remark           VARCHAR(500)          DEFAULT NULL COMMENT '备注',
    create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sample_no (sample_no),
    KEY idx_sample_batch (batch_id),
    KEY idx_sample_project (project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '结论质量抽检';

-- ============================================================
-- 字典
-- ============================================================
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('pilot_status', '试点批次状态', 1),
('sample_result', '抽检一致性', 1),
('sample_type', '抽检类型', 1);

INSERT IGNORE INTO sys_dict_item (type_code, code, name, sort, status, remark) VALUES
('pilot_status', 'DRAFT', '待启动', 1, 1, 'amber'),
('pilot_status', 'RUNNING', '运行中', 2, 1, 'blue'),
('pilot_status', 'COMPLETED', '已完成', 3, 1, 'green'),
('pilot_status', 'STOPPED', '已终止', 4, 1, 'gray'),
('sample_result', 'CONSISTENT', '一致', 1, 1, 'green'),
('sample_result', 'INCONSISTENT', '不一致', 2, 1, 'red'),
('sample_result', 'PENDING', '待判定', 3, 1, 'amber'),
('sample_type', 'RANDOM', '随机抽检', 1, 1, 'blue'),
('sample_type', 'RISK', '高风险抽检', 2, 1, 'amber'),
('sample_type', 'FULL', '全量复核', 3, 1, 'purple');

-- ============================================================
-- 菜单权限
-- ============================================================
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(70, 0, '试点与质量', 'M', '/pilot-root', NULL, NULL, 'DataAnalysis', 32, 1, 1),
(71, 70, '试点运行', 'C', '/pilot', 'pilot/index', 'pilot:list', NULL, 1, 1, 1),
(72, 70, '质量抽检', 'C', '/pilot/sample', 'pilot/sample', 'sample:list', NULL, 2, 1, 1),
(7101, 71, '查看试点批次', 'B', NULL, NULL, 'pilot:view', NULL, 1, 0, 1),
(7102, 71, '新建试点批次', 'B', NULL, NULL, 'pilot:create', NULL, 2, 0, 1),
(7103, 71, '启动试点批次', 'B', NULL, NULL, 'pilot:start', NULL, 3, 0, 1),
(7104, 71, '导出试点报告', 'B', NULL, NULL, 'pilot:report', NULL, 4, 0, 1),
(7105, 71, '导出配置资产', 'B', NULL, NULL, 'pilot:config', NULL, 5, 0, 1),
(7201, 72, '查看抽检结论', 'B', NULL, NULL, 'sample:view', NULL, 1, 0, 1),
(7202, 72, '新增抽检结论', 'B', NULL, NULL, 'sample:create', NULL, 2, 0, 1);

UPDATE sys_menu SET parent_id = 70, name = '试点运行', type = 'C', path = '/pilot',
    component = 'pilot/index', perm = 'pilot:list', sort = 1, visible = 1, status = 1
WHERE id = 71;
UPDATE sys_menu SET parent_id = 70, name = '质量抽检', type = 'C', path = '/pilot/sample',
    component = 'pilot/sample', perm = 'sample:list', sort = 2, visible = 1, status = 1
WHERE id = 72;

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 70), (1, 71), (1, 72), (1, 7101), (1, 7102), (1, 7103), (1, 7104), (1, 7105), (1, 7201), (1, 7202),
(4, 70), (4, 71), (4, 72), (4, 7101), (4, 7102), (4, 7103), (4, 7104), (4, 7105), (4, 7201), (4, 7202);

-- ============================================================
-- 演示：首批试点批次（取项目数最多的已完成任务轮次）
-- ============================================================
INSERT INTO biz_pilot_batch
(batch_no, name, batch_name, task_id, task_name, run_id, status, project_count,
 pass_count, fail_count, insufficient_count, avg_duration, p95_duration, max_duration, throughput,
 sample_count, consistent_count, consistency_rate, operator, start_time, end_time, remark,
 created_by, create_time, update_time)
SELECT 'PILOT-202612-001',
       CONCAT('首批试点运行 · ', t.name), COALESCE(t.batch, ''), t.id, t.name, r.id, 'COMPLETED',
       agg.cnt, agg.pass_cnt, agg.fail_cnt, agg.insufficient_cnt,
       ROUND(agg.avg_d, 1), agg.max_d, agg.max_d,
       CASE WHEN agg.total_sec > 0 THEN ROUND(agg.cnt * 3600 / agg.total_sec, 2) ELSE NULL END,
       0, 0, NULL,
       '债务科 · 试点负责人', r.start_time, r.end_time,
       '首批试点：验证任务执行、报告生成、结论抽检全链路贯通',
       1, r.create_time, NOW()
FROM (
    SELECT tp.task_id
    FROM biz_task_project tp
    GROUP BY tp.task_id
    ORDER BY COUNT(*) DESC, tp.task_id ASC
    LIMIT 1
) pick
JOIN biz_task t ON t.id = pick.task_id
JOIN biz_task_run r ON r.id = (SELECT r2.id FROM biz_task_run r2
                               WHERE r2.task_id = t.id AND r2.status = 'COMPLETED'
                               ORDER BY r2.round_no DESC LIMIT 1)
JOIN (
    SELECT rp.run_id,
           COUNT(*) AS cnt,
           SUM(CASE WHEN rp.status = 'PASS' THEN 1 ELSE 0 END) AS pass_cnt,
           SUM(CASE WHEN rp.status = 'FAIL' THEN 1 ELSE 0 END) AS fail_cnt,
           SUM(CASE WHEN rp.status = 'INSUFFICIENT' THEN 1 ELSE 0 END) AS insufficient_cnt,
           AVG(TIMESTAMPDIFF(SECOND, rp.start_time, rp.end_time)) AS avg_d,
           MAX(TIMESTAMPDIFF(SECOND, rp.start_time, rp.end_time)) AS max_d,
           TIMESTAMPDIFF(SECOND, MIN(rp.start_time), MAX(rp.end_time)) AS total_sec
    FROM biz_task_run_project rp
    GROUP BY rp.run_id
) agg ON agg.run_id = r.id
WHERE NOT EXISTS (SELECT 1 FROM biz_pilot_batch b WHERE b.batch_no = 'PILOT-202612-001');

INSERT INTO biz_pilot_project
(batch_id, project_id, project_code, project_name, unit, project_type, apply_amount, maturity,
 run_id, run_project_id, status, risk_level, review_status, review_result, item_total, duration,
 start_time, end_time, create_time, update_time)
SELECT b.id, p.id, p.project_code, p.project_name, p.unit, p.project_type, p.apply_amount, p.maturity,
       b.run_id, rp.id, rp.status, rp.risk_level, rp.review_status, rp.review_result, rp.item_total,
       TIMESTAMPDIFF(SECOND, rp.start_time, rp.end_time),
       rp.start_time, rp.end_time, NOW(), NOW()
FROM biz_pilot_batch b
JOIN biz_task_run_project rp ON rp.run_id = b.run_id
JOIN biz_project p ON p.id = rp.project_id
WHERE b.batch_no = 'PILOT-202612-001'
  AND NOT EXISTS (SELECT 1 FROM biz_pilot_project pp WHERE pp.batch_id = b.id AND pp.project_id = p.id);

-- 第二批试点（待启动）：取另一条已发布任务
INSERT INTO biz_pilot_batch
(batch_no, name, batch_name, task_id, task_name, status, project_count, sample_count, consistent_count,
 operator, remark, created_by, create_time, update_time)
SELECT 'PILOT-202612-002', CONCAT('第二批试点 · ', t.name), COALESCE(t.batch, ''),
       t.id, t.name, 'DRAFT', COUNT(tp.project_id), 0, 0,
       '债务科 · 试点负责人', '待启动：验证试点批次的多轮执行与指标复核', 1, NOW(), NOW()
FROM biz_task t
JOIN biz_task_project tp ON tp.task_id = t.id
WHERE t.publish_status = 'PUBLISHED'
  AND t.id <> (SELECT task_id FROM biz_pilot_batch WHERE batch_no = 'PILOT-202612-001')
GROUP BY t.id, t.name, t.batch
ORDER BY t.id DESC
LIMIT 1
ON DUPLICATE KEY UPDATE update_time = NOW();

INSERT INTO biz_pilot_project
(batch_id, project_id, project_code, project_name, unit, project_type, apply_amount, maturity,
 status, create_time, update_time)
SELECT b.id, p.id, p.project_code, p.project_name, p.unit, p.project_type, p.apply_amount, p.maturity,
       'PENDING', NOW(), NOW()
FROM biz_pilot_batch b
JOIN biz_task_project tp ON tp.task_id = b.task_id
JOIN biz_project p ON p.id = tp.project_id
WHERE b.batch_no = 'PILOT-202612-002'
  AND NOT EXISTS (SELECT 1 FROM biz_pilot_project pp WHERE pp.batch_id = b.id AND pp.project_id = p.id);

-- ============================================================
-- 演示：结论抽检（抽取首批试点任务已完成轮次的审核项，约 93% 一致）
-- ============================================================
INSERT INTO biz_quality_sample
(sample_no, batch_id, pilot_project_id, project_id, project_code, project_name, dim, item_sort,
 ai_conclusion, human_conclusion, consistent, sample_type, status, diff_reason,
 sample_by, sample_time, reviewer, review_time, create_time, update_time)
SELECT CONCAT('QC-202612-', LPAD(x.rn, 3, '0')), b.id, pp.id, x.project_id,
       p.project_code, p.project_name, x.dim, x.sort, x.conclusion,
       CASE WHEN x.rn IN (7, 19) THEN
                CASE x.conclusion WHEN 'PASS' THEN 'FAIL' WHEN 'FAIL' THEN 'INSUFFICIENT' ELSE 'PASS' END
            ELSE x.conclusion END,
       CASE WHEN x.rn IN (7, 19) THEN 0 ELSE 1 END,
       CASE WHEN x.rn % 7 = 0 THEN 'RISK' ELSE 'RANDOM' END,
       'DONE',
       CASE WHEN x.rn = 7 THEN 'AI 判定材料缺失，人工复核确认补充说明后维持原结论口径'
            WHEN x.rn = 19 THEN '政策适用口径理解差异，经复核按最新口径调整人工结论'
            ELSE NULL END,
       '债务科 · 质检员', DATE_ADD(COALESCE(b.end_time, NOW()), INTERVAL x.rn * 25 MINUTE),
       '债务科 · 复核员', DATE_ADD(COALESCE(b.end_time, NOW()), INTERVAL x.rn * 25 + 20 MINUTE),
       NOW(), NOW()
FROM (
    SELECT i2.id, i2.project_id, i2.dim, i2.sort, i2.conclusion,
           ROW_NUMBER() OVER (ORDER BY i2.run_id DESC, i2.run_project_id ASC, i2.sort ASC) AS rn
    FROM biz_task_run_project_item i2
    JOIN biz_task_run r2 ON r2.id = i2.run_id
    WHERE r2.task_id = (SELECT task_id FROM biz_pilot_batch WHERE batch_no = 'PILOT-202612-001')
      AND r2.status = 'COMPLETED'
      AND i2.conclusion IS NOT NULL
) x
JOIN biz_pilot_batch b ON b.batch_no = 'PILOT-202612-001'
JOIN biz_pilot_project pp ON pp.batch_id = b.id AND pp.project_id = x.project_id
JOIN biz_project p ON p.id = x.project_id
WHERE x.rn <= 30
  AND NOT EXISTS (SELECT 1 FROM biz_quality_sample s
                  WHERE s.sample_no = CONCAT('QC-202612-', LPAD(x.rn, 3, '0')));

-- 抽检统计回填
UPDATE biz_pilot_batch b
SET b.sample_count = (SELECT COUNT(*) FROM biz_quality_sample s WHERE s.batch_id = b.id),
    b.consistent_count = (SELECT COUNT(*) FROM biz_quality_sample s WHERE s.batch_id = b.id AND s.consistent = 1),
    b.consistency_rate = (SELECT ROUND(SUM(CASE WHEN s.consistent = 1 THEN 1 ELSE 0 END) * 100 / COUNT(*), 2)
                          FROM biz_quality_sample s WHERE s.batch_id = b.id)
WHERE b.batch_no = 'PILOT-202612-001'
  AND EXISTS (SELECT 1 FROM biz_quality_sample s WHERE s.batch_id = b.id);
