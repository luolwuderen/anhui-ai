-- ============================================================
-- V7 人工复核工作台：审核项明细、复核结论字段、复核字典与菜单权限
-- 说明：DDL 执行一次；数据回填带 NOT EXISTS 条件，可重复执行
-- ============================================================

ALTER TABLE biz_task_run_project
    ADD COLUMN risk_level      VARCHAR(20)  NOT NULL DEFAULT 'LOW' COMMENT '风险等级 LOW/MID/HIGH' AFTER review_status,
    ADD COLUMN item_total      INT          NOT NULL DEFAULT 0 COMMENT '审核项总数' AFTER risk_level,
    ADD COLUMN confirmed_count INT          NOT NULL DEFAULT 0 COMMENT '已确认审核项数' AFTER item_total,
    ADD COLUMN review_result   VARCHAR(20)           DEFAULT NULL COMMENT '人工复核结论 PASS/FAIL' AFTER confirmed_count,
    ADD COLUMN review_opinion  VARCHAR(500)          DEFAULT NULL COMMENT '人工复核意见' AFTER review_result,
    ADD COLUMN reviewer_id     BIGINT                DEFAULT NULL COMMENT '复核人ID' AFTER review_opinion,
    ADD COLUMN reviewer_name   VARCHAR(64)           DEFAULT NULL COMMENT '复核人姓名' AFTER reviewer_id,
    ADD COLUMN review_time     DATETIME              DEFAULT NULL COMMENT '复核完成时间' AFTER reviewer_name;

CREATE TABLE IF NOT EXISTS biz_task_run_project_item (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    run_project_id  BIGINT       NOT NULL COMMENT '轮次项目ID',
    run_id          BIGINT       NOT NULL COMMENT '轮次ID',
    task_id         BIGINT       NOT NULL COMMENT '任务ID',
    project_id      BIGINT       NOT NULL COMMENT '项目ID',
    dim             VARCHAR(120) NOT NULL COMMENT '审核项（审核维度）',
    rule_code       VARCHAR(60)           DEFAULT NULL COMMENT '规则编号',
    rule_desc       VARCHAR(500)          DEFAULT NULL COMMENT '规则校验要求',
    risk_level      VARCHAR(20)  NOT NULL DEFAULT 'LOW' COMMENT '规则风险等级 LOW/MID/HIGH',
    conclusion      VARCHAR(20)  NOT NULL COMMENT 'AI 结论 PASS/FAIL/INSUFFICIENT',
    basis           TEXT                  DEFAULT NULL COMMENT '判定依据',
    hint            VARCHAR(500)          DEFAULT NULL COMMENT '人工研判提示',
    summary         TEXT                  DEFAULT NULL COMMENT '规则执行摘要',
    location_file   VARCHAR(200)          DEFAULT NULL COMMENT '依据文件',
    location_field  VARCHAR(120)          DEFAULT NULL COMMENT '原文定位',
    confirm_result  VARCHAR(20)           DEFAULT NULL COMMENT '人工确认结论 PASS/FAIL/INSUFFICIENT',
    confirm_opinion VARCHAR(500)          DEFAULT NULL COMMENT '人工确认意见',
    confirmed       TINYINT      NOT NULL DEFAULT 0 COMMENT '是否已确认',
    confirm_by      VARCHAR(64)           DEFAULT NULL COMMENT '确认人',
    confirm_time    DATETIME              DEFAULT NULL COMMENT '确认时间',
    sort            INT          NOT NULL DEFAULT 0 COMMENT '排序',
    PRIMARY KEY (id),
    UNIQUE KEY uk_rp_item (run_project_id, sort),
    KEY idx_rp_item_project (run_project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '轮次项目审核项（人工复核明细）';

-- 复核结论与风险等级字典
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('task_review_result', '人工复核结论', 1),
('review_risk_level', '审核风险等级', 1);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'task_review_result', 'PASS', '通过', 1, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'task_review_result' AND code = 'PASS');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'task_review_result', 'FAIL', '不通过', 2, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'task_review_result' AND code = 'FAIL');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'review_risk_level', 'LOW', '低风险', 1, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'review_risk_level' AND code = 'LOW');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'review_risk_level', 'MID', '中风险', 2, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'review_risk_level' AND code = 'MID');
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'review_risk_level', 'HIGH', '高风险', 3, 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'review_risk_level' AND code = 'HIGH');

-- 复核操作权限
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5401, 31, '复核处理', 'B', NULL, NULL, 'review:handle', NULL, 1, 0, 1),
(5402, 31, '一键复核', 'B', NULL, NULL, 'review:batch', NULL, 2, 0, 1);

-- 人工复核菜单开放给系统管理员 / 安全管理员 / 审计管理员（业务用户沿用原授权）
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 30), (1, 31), (1, 5401), (1, 5402),
(2, 30), (2, 31), (2, 5401), (2, 5402),
(3, 30), (3, 31), (3, 5401), (3, 5402),
(4, 5401), (4, 5402);

-- ============================================================
-- 演示数据回填：为已有执行结果生成审核项
-- 审核项模板（与执行器中的模板保持一致）
-- ============================================================
INSERT INTO biz_task_run_project_item
(run_project_id, run_id, task_id, project_id, dim, rule_code, rule_desc, risk_level,
 conclusion, basis, hint, summary, location_file, location_field, sort)
SELECT x.rp_id, x.run_id, x.task_id, x.project_id, x.dim, x.rule_code, x.rule_desc, x.risk_level,
       x.conclusion,
       CASE x.conclusion
           WHEN 'PASS' THEN CONCAT('经比对《实施方案》《财务评价报告》《法律意见书》相关章节，', x.dim, '未发现异常，与申报信息一致。')
           WHEN 'FAIL' THEN CONCAT('经比对，', x.dim, '存在不符合要求的情形，需人工核验原件后确认。')
           ELSE CONCAT(x.dim, '相关材料扫描件关键要素无法识别，现有证据不足以形成确定结论。')
       END,
       'AI 仅输出规则执行结果与依据摘要，最终结论须由复核人确认。',
       CONCAT('规则 ', x.rule_code, ' 执行完成，结论为「', x.conclusion, '」，模型置信度 ', x.confidence,
              '。以上为规则执行结果的汇总说明，不替代人工判断。'),
       '项目实施方案.pdf', '第 3 页 · 项目概况', x.sort
FROM (
    SELECT rp.id AS rp_id, rp.run_id, rp.task_id, rp.project_id,
           d.sort, d.dim, d.rule_code, d.rule_desc, d.risk_level,
           CASE
               WHEN rp.status = 'PASS' THEN 'PASS'
               WHEN rp.status = 'FAIL' THEN CASE WHEN d.sort IN (2, 4) THEN 'FAIL' ELSE 'PASS' END
               WHEN rp.status = 'INSUFFICIENT' THEN CASE WHEN d.sort IN (1, 4) THEN 'INSUFFICIENT' ELSE 'PASS' END
           END AS conclusion,
           CASE d.sort WHEN 1 THEN '0.89' WHEN 2 THEN '0.94' WHEN 3 THEN '0.91' ELSE '0.86' END AS confidence
    FROM biz_task_run_project rp
    JOIN (
        SELECT 1 AS sort, '文本内一致性：一案两书关键要素同文一致性' AS dim, 'R-2026-062' AS rule_code,
               '一案两书关键要素在两个及以上文本中取值一致，项目名称、总投资、发债金额、债券期限、覆盖倍数、建设期不得前后矛盾。' AS rule_desc,
               'LOW' AS risk_level
        UNION ALL
        SELECT 2, '材料合规性：实施方案盖章规范性核验', 'R-2026-021',
               '实施方案落款须齐备项目单位章、主管部门章、财政部门章，章内单位名称与文本一致，不得遮挡或模糊。',
               'MID'
        UNION ALL
        SELECT 3, '项目一致性：项目名称一致性校验', 'R-2026-063',
               '一案两书、项目信息表与项目库台账中的项目名称需逐字符一致。',
               'LOW'
        UNION ALL
        SELECT 4, '财务合理性：本息覆盖倍数测算', 'R-2026-071',
               '本息覆盖倍数不低于 1.2，收益测算口径与实施方案一致，收入依据须可追溯。',
               'HIGH'
    ) d
    WHERE rp.status IN ('PASS', 'FAIL', 'INSUFFICIENT')
) x
WHERE NOT EXISTS (
    SELECT 1 FROM biz_task_run_project_item i
    WHERE i.run_project_id = x.rp_id AND i.sort = x.sort
);

-- 未复核项目的风险等级与审核项数量
UPDATE biz_task_run_project rp
SET rp.risk_level = CASE
        WHEN rp.status = 'FAIL' THEN 'HIGH'
        WHEN rp.status = 'INSUFFICIENT' THEN 'MID'
        ELSE 'LOW'
    END,
    rp.item_total = (SELECT COUNT(*) FROM biz_task_run_project_item i WHERE i.run_project_id = rp.id)
WHERE rp.status IN ('PASS', 'FAIL', 'INSUFFICIENT');

-- 已复核演示数据：写入人工结论与复核人
UPDATE biz_task_run_project
SET review_result = CASE WHEN status = 'PASS' THEN 'PASS' ELSE 'FAIL' END,
    review_opinion = CASE WHEN status = 'PASS' THEN '同意 AI 建议结论，材料齐备。'
                          ELSE '人工核验原件后调整结论，退回申报单位补充材料。' END,
    reviewer_name = '债务科 · 复核员',
    review_time = COALESCE(end_time, NOW())
WHERE review_status = 'DONE' AND review_result IS NULL;

-- 已复核项目：审核项全部确认留痕
UPDATE biz_task_run_project_item i
JOIN biz_task_run_project rp ON rp.id = i.run_project_id
SET i.confirmed = 1,
    i.confirm_result = i.conclusion,
    i.confirm_opinion = COALESCE(rp.review_opinion, '同意 AI 结论'),
    i.confirm_by = rp.reviewer_name,
    i.confirm_time = rp.review_time
WHERE rp.review_status = 'DONE';

-- 复核中演示项目：前两项已确认，进度 2/4
UPDATE biz_task_run_project_item i
JOIN biz_task_run_project rp ON rp.id = i.run_project_id
SET i.confirmed = 1,
    i.confirm_result = i.conclusion,
    i.confirm_opinion = '核对底稿一致，确认 AI 结论。',
    i.confirm_by = '债务科 · 复核员',
    i.confirm_time = COALESCE(rp.end_time, NOW())
WHERE rp.review_status = 'DOING' AND i.sort <= 2;

UPDATE biz_task_run_project rp
SET rp.confirmed_count = (SELECT COUNT(*) FROM biz_task_run_project_item i
                          WHERE i.run_project_id = rp.id AND i.confirmed = 1);
