-- ============================================================
-- V16 项目审核报告管理 + 审核报告模板
-- 说明：DDL 一次执行；数据写入均带 NOT EXISTS / INSERT IGNORE，可重复执行
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_report_template (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    name         VARCHAR(120) NOT NULL COMMENT '模板名称',
    version      VARCHAR(20)  NOT NULL DEFAULT 'V1.0' COMMENT '当前版本号',
    content_html MEDIUMTEXT            DEFAULT NULL COMMENT '正文（含占位字段标签）',
    config_json  TEXT                  DEFAULT NULL COMMENT '版式配置快照',
    status       TINYINT      NOT NULL DEFAULT 1 COMMENT '1 启用 0 停用',
    created_by   VARCHAR(64)           DEFAULT NULL COMMENT '创建人',
    updated_by   VARCHAR(64)           DEFAULT NULL COMMENT '最近保存人',
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tpl_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '审核报告模板';

CREATE TABLE IF NOT EXISTS biz_report_template_version (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    template_id  BIGINT       NOT NULL COMMENT '模板ID',
    version_no   VARCHAR(20)  NOT NULL COMMENT '版本号',
    content_html MEDIUMTEXT            DEFAULT NULL COMMENT '版本正文快照',
    config_json  TEXT                  DEFAULT NULL COMMENT '版本配置快照',
    change_note  VARCHAR(500)          DEFAULT NULL COMMENT '版本变更说明',
    created_by   VARCHAR(64)           DEFAULT NULL COMMENT '操作人',
    created_name VARCHAR(64)           DEFAULT NULL COMMENT '操作人姓名',
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tpl_version (template_id, version_no),
    KEY idx_tpl_version (template_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '审核报告模板版本快照';

CREATE TABLE IF NOT EXISTS biz_audit_report (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    report_no       VARCHAR(64)  NOT NULL COMMENT '报告编号',
    project_id      BIGINT       NOT NULL COMMENT '项目ID',
    project_code    VARCHAR(64)           DEFAULT NULL COMMENT '项目编码',
    project_name    VARCHAR(200)          DEFAULT NULL COMMENT '项目名称',
    batch_name      VARCHAR(120)          DEFAULT NULL COMMENT '申报批次',
    task_id         BIGINT                DEFAULT NULL COMMENT '任务ID',
    task_name       VARCHAR(200)          DEFAULT NULL COMMENT '任务名称',
    run_id          BIGINT                DEFAULT NULL COMMENT '轮次ID',
    run_project_id  BIGINT       NOT NULL COMMENT '轮次项目ID',
    conclusion      VARCHAR(20)  NOT NULL DEFAULT 'PASS' COMMENT '审核结论 PASS/FAIL/INSUFFICIENT',
    risk_level      VARCHAR(20)  NOT NULL DEFAULT 'LOW' COMMENT '风险等级 LOW/MID/HIGH',
    status          VARCHAR(20)  NOT NULL DEFAULT 'DRAFT' COMMENT '报告状态 DRAFT/FINAL/ARCHIVED',
    template_id     BIGINT                DEFAULT NULL COMMENT '模板ID',
    template_name   VARCHAR(120)          DEFAULT NULL COMMENT '模板名称',
    template_version VARCHAR(20)          DEFAULT NULL COMMENT '模板版本',
    content_html    MEDIUMTEXT            DEFAULT NULL COMMENT '报告正文快照',
    content_json    MEDIUMTEXT            DEFAULT NULL COMMENT '报告结构化数据快照',
    generated_by    BIGINT                DEFAULT NULL COMMENT '生成人ID',
    generated_name  VARCHAR(64)           DEFAULT NULL COMMENT '生成人姓名',
    generated_time  DATETIME              DEFAULT NULL COMMENT '生成时间',
    finalized_by    BIGINT                DEFAULT NULL COMMENT '终稿确认人ID',
    finalized_name  VARCHAR(64)           DEFAULT NULL COMMENT '终稿确认人姓名',
    finalized_time  DATETIME              DEFAULT NULL COMMENT '终稿生成时间',
    archived_by     BIGINT                DEFAULT NULL COMMENT '归档人ID',
    archived_name   VARCHAR(64)           DEFAULT NULL COMMENT '归档人姓名',
    archived_time   DATETIME              DEFAULT NULL COMMENT '归档时间',
    case_flag       TINYINT      NOT NULL DEFAULT 0 COMMENT '是否典型案例',
    case_title      VARCHAR(200)          DEFAULT NULL COMMENT '案例标题',
    case_kb_id      BIGINT                DEFAULT NULL COMMENT '目标知识库ID',
    case_kb_code    VARCHAR(64)           DEFAULT NULL COMMENT '目标知识库编号',
    case_kb_name    VARCHAR(120)          DEFAULT NULL COMMENT '目标知识库名称',
    case_mask_json  VARCHAR(1000)         DEFAULT NULL COMMENT '脱敏配置',
    case_marked_by  VARCHAR(64)           DEFAULT NULL COMMENT '案例标记人',
    case_marked_at  DATETIME              DEFAULT NULL COMMENT '案例标记时间',
    version_no      VARCHAR(20)           DEFAULT NULL COMMENT '模板版本快照',
    watermark       VARCHAR(120)          DEFAULT NULL COMMENT '水印文案',
    remark          VARCHAR(500)          DEFAULT NULL COMMENT '备注',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_report_no (report_no),
    UNIQUE KEY uk_report_run_project (run_project_id),
    KEY idx_report_status (status),
    KEY idx_report_project (project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '项目审核报告';

CREATE TABLE IF NOT EXISTS biz_audit_report_item (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    report_id         BIGINT       NOT NULL COMMENT '报告ID',
    sort              INT          NOT NULL DEFAULT 0 COMMENT '序号',
    dim               VARCHAR(120)          DEFAULT NULL COMMENT '审核项',
    rule_code         VARCHAR(60)           DEFAULT NULL COMMENT '规则编号',
    rule_desc         VARCHAR(500)          DEFAULT NULL COMMENT '审核规则',
    ai_conclusion     VARCHAR(20)           DEFAULT NULL COMMENT 'AI 评审结论',
    ai_basis          TEXT                  DEFAULT NULL COMMENT 'AI 分析摘要',
    ai_summary        TEXT                  DEFAULT NULL COMMENT 'AI 执行摘要',
    confirm_conclusion VARCHAR(20)          DEFAULT NULL COMMENT '确认结论',
    confirm_opinion   VARCHAR(500)          DEFAULT NULL COMMENT '确认意见',
    confirmed         TINYINT      NOT NULL DEFAULT 0 COMMENT '是否已确认',
    risk_level        VARCHAR(20)  NOT NULL DEFAULT 'LOW' COMMENT '风险等级',
    trace_json        VARCHAR(1000)         DEFAULT NULL COMMENT '追溯来源快照',
    location_file     VARCHAR(200)          DEFAULT NULL COMMENT '依据文件',
    location_field    VARCHAR(120)          DEFAULT NULL COMMENT '原文定位',
    create_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_report_item (report_id, sort),
    KEY idx_report_item (report_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '项目审核报告审核明细';

CREATE TABLE IF NOT EXISTS biz_report_annotation (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    report_id   BIGINT       NOT NULL COMMENT '报告ID',
    user_id     BIGINT       NOT NULL COMMENT '批注人ID',
    user_name   VARCHAR(64)           DEFAULT NULL COMMENT '批注人姓名',
    quote       VARCHAR(500)          DEFAULT NULL COMMENT '批注引文',
    note        VARCHAR(1000)         DEFAULT NULL COMMENT '批注内容',
    type        VARCHAR(20)  NOT NULL DEFAULT 'NOTE' COMMENT '批注类型',
    chapter     VARCHAR(60)           DEFAULT NULL COMMENT '所在章节',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_report_annotation (report_id, user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '审核报告批注';

-- ============================================================
-- 字典
-- ============================================================
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('report_status', '报告状态', 1),
('report_conclusion', '报告审核结论', 1),
('report_case_mask', '案例脱敏配置', 1),
('report_field', '报告项目信息字段', 1),
('report_block', '报告正文区块', 1);

INSERT IGNORE INTO sys_dict_item (type_code, code, name, sort, status, remark) VALUES
('report_status', 'DRAFT', '初稿', 1, 1, 'amber'),
('report_status', 'FINAL', '终稿', 2, 1, 'green'),
('report_status', 'ARCHIVED', '已归档', 3, 1, 'gray'),
('report_conclusion', 'PASS', '通过', 1, 1, 'green'),
('report_conclusion', 'FAIL', '不通过', 2, 1, 'red'),
('report_conclusion', 'INSUFFICIENT', '依据不足', 3, 1, 'amber'),
('report_case_mask', 'PROJ', '项目名称 → 某市 + 项目类型 + 代号', 1, 1, 'project'),
('report_case_mask', 'ORG', '申报单位 / 主管部门泛化，去统一社会信用代码', 2, 1, 'org'),
('report_case_mask', 'AMT', '金额保留量级，抹去元级精确值', 3, 1, 'amount'),
('report_case_mask', 'DOCNO', '文号保留年份，序号掩码', 4, 1, 'docno'),
('report_case_mask', 'DATE', '日期精确到月', 5, 1, 'date'),
('report_case_mask', 'PERSON', '姓名 / 联系方式 / 手写签字剔除', 6, 1, 'person'),
('report_field', 'PROJECT_NAME', '项目名称', 1, 1, NULL),
('report_field', 'PROJECT_CODE', '项目编码', 2, 1, NULL),
('report_field', 'UNIT', '申报单位', 3, 1, NULL),
('report_field', 'BATCH', '申报批次', 4, 1, NULL),
('report_field', 'REGION', '所属地区', 5, 1, NULL),
('report_field', 'PROJECT_TYPE', '项目类型', 6, 1, NULL),
('report_field', 'APPLY_AMOUNT', '本次申请金额', 7, 1, NULL),
('report_field', 'MATURITY', '债券期限', 8, 1, NULL),
('report_field', 'REPORT_NO', '报告编号', 9, 1, NULL),
('report_field', 'GEN_DATE', '生成日期', 10, 1, NULL),
('report_field', 'CONCLUSION', '审核结论', 11, 1, NULL),
('report_field', 'RISK_LEVEL', '风险等级', 12, 1, NULL),
('report_field', 'REVIEW_OPINION', '复核意见', 13, 1, NULL),
('report_block', 'PROJECT_TABLE', '项目基本情况表', 1, 1, NULL),
('report_block', 'CONCLUSION_BLOCK', '审核结论段落', 2, 1, NULL),
('report_block', 'ITEMS_TABLE', '审核明细表', 3, 1, NULL),
('report_block', 'SUGGESTION_BLOCK', '处理建议段落', 4, 1, NULL),
('report_block', 'TRACE_BLOCK', '追溯与留痕', 5, 1, NULL),
('report_block', 'SIGN_BLOCK', '签章区', 6, 1, NULL);

-- ============================================================
-- 菜单权限
-- ============================================================
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(40, 0, '报告管理', 'M', '/report-root', NULL, NULL, 'Document', 31, 1, 1),
(41, 40, '项目审核报告管理', 'C', '/report', 'report/index', 'report:list', NULL, 1, 1, 1),
(42, 40, '审核报告模板', 'C', '/report/template', 'report/template', 'report:template', NULL, 2, 1, 1),
(4101, 41, '查看报告', 'B', NULL, NULL, 'report:view', NULL, 1, 0, 1),
(4102, 41, '下载报告', 'B', NULL, NULL, 'report:download', NULL, 2, 0, 1),
(4103, 41, '归档报告', 'B', NULL, NULL, 'report:archive', NULL, 3, 0, 1),
(4104, 41, '标记典型案例', 'B', NULL, NULL, 'report:case', NULL, 4, 0, 1),
(4201, 42, '新建模板', 'B', NULL, NULL, 'report:template:create', NULL, 1, 0, 1),
(4202, 42, '保存模板', 'B', NULL, NULL, 'report:template:save', NULL, 2, 0, 1);

UPDATE sys_menu SET parent_id = 40, name = '项目审核报告管理', type = 'C', path = '/report',
    component = 'report/index', perm = 'report:list', sort = 1, visible = 1, status = 1
WHERE id = 41;
UPDATE sys_menu SET parent_id = 40, name = '审核报告模板', type = 'C', path = '/report/template',
    component = 'report/template', perm = 'report:template', sort = 2, visible = 1, status = 1
WHERE id = 42;

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 40), (1, 41), (1, 42), (1, 4101), (1, 4102), (1, 4103), (1, 4104), (1, 4201), (1, 4202),
(4, 40), (4, 41), (4, 42), (4, 4101), (4, 4102), (4, 4103), (4, 4104), (4, 4201), (4, 4202);

-- ============================================================
-- 演示模板：标准版 / 精简版，各两个版本快照
-- ============================================================
INSERT INTO biz_report_template (name, version, content_html, config_json, status, created_by, updated_by)
SELECT '专项债券项目审核报告（标准版）', 'V1.1',
'<h1>专项债券项目发行审核报告</h1><p class="doc-sub">（AI 辅助审核 + 人工复核确认）</p><p class="doc-no">报告编号：<span class="te-ph" contenteditable="false" data-field="REPORT_NO">报告编号</span>　　生成日期：<span class="te-ph" contenteditable="false" data-field="GEN_DATE">生成日期</span></p><h2>一、项目基本情况</h2><span class="te-ph te-block" contenteditable="false" data-field="PROJECT_TABLE">项目基本情况表</span><h2>二、审核结论</h2><span class="te-ph te-block" contenteditable="false" data-field="CONCLUSION_BLOCK">审核结论段落</span><h2>三、审核明细</h2><span class="te-ph te-block" contenteditable="false" data-field="ITEMS_TABLE">审核明细表</span><h2>四、处理建议</h2><span class="te-ph te-block" contenteditable="false" data-field="SUGGESTION_BLOCK">处理建议段落</span><h2>五、追溯与留痕</h2><span class="te-ph te-block" contenteditable="false" data-field="TRACE_BLOCK">追溯与留痕</span><span class="te-ph te-block" contenteditable="false" data-field="SIGN_BLOCK">签章区</span>',
'{"font":"FangSong","size":"13.5","lineHeight":"2"}', 1, '系统管理员', '系统管理员'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_report_template WHERE name = '专项债券项目审核报告（标准版）');

INSERT INTO biz_report_template (name, version, content_html, config_json, status, created_by, updated_by)
SELECT '专项债券项目审核报告（精简版）', 'V1.1',
'<h1>专项债券项目发行审核报告</h1><p class="doc-sub">一项目一报告 · 重点问题摘要</p><p class="doc-no">报告编号：<span class="te-ph" contenteditable="false" data-field="REPORT_NO">报告编号</span>　　生成日期：<span class="te-ph" contenteditable="false" data-field="GEN_DATE">生成日期</span></p><h2>一、项目基本情况</h2><span class="te-ph te-block" contenteditable="false" data-field="PROJECT_TABLE">项目基本情况表</span><h2>二、审核结论</h2><span class="te-ph te-block" contenteditable="false" data-field="CONCLUSION_BLOCK">审核结论段落</span><h2>三、审核明细</h2><span class="te-ph te-block" contenteditable="false" data-field="ITEMS_TABLE">审核明细表</span><h2>四、处理建议</h2><span class="te-ph te-block" contenteditable="false" data-field="SUGGESTION_BLOCK">处理建议段落</span><h2>五、追溯与留痕</h2><span class="te-ph te-block" contenteditable="false" data-field="TRACE_BLOCK">追溯与留痕</span><span class="te-ph te-block" contenteditable="false" data-field="SIGN_BLOCK">签章区</span>',
'{"font":"SimSun","size":"12","lineHeight":"1.9"}', 1, '系统管理员', '系统管理员'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_report_template WHERE name = '专项债券项目审核报告（精简版）');

-- 标准版 V1.0 快照（首版，无签章区）
INSERT INTO biz_report_template_version (template_id, version_no, content_html, config_json, change_note, created_by, created_name)
SELECT t.id, 'V1.0',
REPLACE(t.content_html, '<span class="te-ph te-block" contenteditable="false" data-field="SIGN_BLOCK">签章区</span>', ''),
'{"font":"FangSong","size":"13.5","lineHeight":"2"}', '创建模板', '系统管理员', '系统管理员'
FROM biz_report_template t
WHERE t.name = '专项债券项目审核报告（标准版）'
  AND NOT EXISTS (SELECT 1 FROM biz_report_template_version v WHERE v.template_id = t.id AND v.version_no = 'V1.0');

INSERT INTO biz_report_template_version (template_id, version_no, content_html, config_json, change_note, created_by, created_name)
SELECT t.id, 'V1.1', t.content_html, t.config_json, '补充签章区与追溯章节', '系统管理员', '系统管理员'
FROM biz_report_template t
WHERE t.name = '专项债券项目审核报告（标准版）'
  AND NOT EXISTS (SELECT 1 FROM biz_report_template_version v WHERE v.template_id = t.id AND v.version_no = 'V1.1');

INSERT INTO biz_report_template_version (template_id, version_no, content_html, config_json, change_note, created_by, created_name)
SELECT t.id, 'V1.0',
REPLACE(t.content_html, '<span class="te-ph te-block" contenteditable="false" data-field="TRACE_BLOCK">追溯与留痕</span>', ''),
'{"font":"SimSun","size":"12","lineHeight":"1.9"}', '创建模板', '系统管理员', '系统管理员'
FROM biz_report_template t
WHERE t.name = '专项债券项目审核报告（精简版）'
  AND NOT EXISTS (SELECT 1 FROM biz_report_template_version v WHERE v.template_id = t.id AND v.version_no = 'V1.0');

INSERT INTO biz_report_template_version (template_id, version_no, content_html, config_json, change_note, created_by, created_name)
SELECT t.id, 'V1.1', t.content_html, t.config_json, '补充追溯与留痕章节', '系统管理员', '系统管理员'
FROM biz_report_template t
WHERE t.name = '专项债券项目审核报告（精简版）'
  AND NOT EXISTS (SELECT 1 FROM biz_report_template_version v WHERE v.template_id = t.id AND v.version_no = 'V1.1');

-- ============================================================
-- 演示报告：取最近执行完成的 6 个项目（2 初稿 / 2 终稿 / 2 已归档）
-- ============================================================
INSERT INTO biz_audit_report
(report_no, project_id, project_code, project_name, batch_name, task_id, task_name, run_id, run_project_id,
 conclusion, risk_level, status, template_id, template_name, template_version, generated_by, generated_name,
 generated_time, finalized_by, finalized_name, finalized_time, archived_by, archived_name, archived_time,
 version_no, watermark, create_time, update_time)
SELECT CONCAT('RPT-', REPLACE(p.project_code, 'CZB-', ''), '-R', x.run_id), x.project_id, p.project_code, p.project_name,
       COALESCE(p.batch, t.batch), x.task_id, t.name, x.run_id, x.rp_id,
       CASE WHEN rp.review_status = 'DONE' AND rp.review_result IS NOT NULL THEN rp.review_result ELSE rp.status END,
       COALESCE(rp.risk_level, 'LOW'),
       CASE x.rn WHEN 1 THEN 'ARCHIVED' WHEN 2 THEN 'ARCHIVED' WHEN 3 THEN 'FINAL' WHEN 4 THEN 'FINAL' ELSE 'DRAFT' END,
       tpl.id, tpl.name, tpl.version,
       NULL, '系统生成', COALESCE(rp.end_time, NOW()),
       NULL, NULL, NULL,
       NULL, NULL, NULL,
       tpl.version,
       CASE WHEN x.rn <= 4 THEN '内部审核 · 不得外传' ELSE '初稿 · 仅供复核' END,
       COALESCE(rp.end_time, NOW()), NOW()
FROM (
    SELECT rp2.id AS rp_id, rp2.project_id, rp2.task_id, rp2.run_id,
           ROW_NUMBER() OVER (ORDER BY rp2.id DESC) AS rn
    FROM biz_task_run_project rp2
    JOIN biz_project p2 ON p2.id = rp2.project_id
    JOIN biz_task t2 ON t2.id = rp2.task_id
    WHERE rp2.status IN ('PASS', 'FAIL', 'INSUFFICIENT')
    ORDER BY rp2.id DESC
    LIMIT 6
) x
JOIN biz_task_run_project rp ON rp.id = x.rp_id
JOIN biz_project p ON p.id = x.project_id
JOIN biz_task t ON t.id = x.task_id
LEFT JOIN (SELECT id, name, version FROM biz_report_template ORDER BY id ASC LIMIT 1) tpl ON 1 = 1
WHERE NOT EXISTS (SELECT 1 FROM biz_audit_report r WHERE r.run_project_id = x.rp_id);

-- 终稿 / 已归档报告补齐终稿确认人与时间，已归档补齐归档留痕
UPDATE biz_audit_report
SET finalized_by = 1, finalized_name = '债务科 · 复核员',
    finalized_time = DATE_ADD(COALESCE(generated_time, NOW()), INTERVAL 20 MINUTE)
WHERE status IN ('FINAL', 'ARCHIVED') AND finalized_time IS NULL;

UPDATE biz_audit_report
SET archived_by = 1, archived_name = '债务科 · 档案管理员',
    archived_time = DATE_ADD(COALESCE(finalized_time, generated_time, NOW()), INTERVAL 1 DAY)
WHERE status = 'ARCHIVED' AND archived_time IS NULL;

-- 报告审核明细：由轮次审核项回填
INSERT INTO biz_audit_report_item
(report_id, sort, dim, rule_code, rule_desc, ai_conclusion, ai_basis, ai_summary,
 confirm_conclusion, confirm_opinion, confirmed, risk_level, trace_json, location_file, location_field)
SELECT r.id, i.sort, i.dim, i.rule_code, i.rule_desc, i.conclusion, i.basis, i.summary,
       i.confirm_result, i.confirm_opinion, i.confirmed, i.risk_level,
       JSON_OBJECT('ruleCode', i.rule_code, 'ruleDesc', i.rule_desc, 'file', i.location_file, 'field', i.location_field),
       i.location_file, i.location_field
FROM biz_audit_report r
JOIN biz_task_run_project_item i ON i.run_project_id = r.run_project_id
WHERE NOT EXISTS (
    SELECT 1 FROM biz_audit_report_item ri WHERE ri.report_id = r.id AND ri.sort = i.sort
);

-- 一份已归档报告标记为典型案例（固定沉淀至典型案例库）
UPDATE biz_audit_report r
JOIN biz_kb_lib k ON k.type = '案例'
JOIN (SELECT MIN(r2.id) AS min_id FROM biz_audit_report r2 WHERE r2.status = 'ARCHIVED') m ON m.min_id = r.id
SET r.case_flag = 1,
    r.case_title = CONCAT(r.project_name, '审核研判案例'),
    r.case_kb_id = k.id,
    r.case_kb_code = CONCAT('KB-', LPAD(k.id, 4, '0')),
    r.case_kb_name = k.name,
    r.case_mask_json = '["PROJ","ORG","AMT","DOCNO","DATE","PERSON"]',
    r.case_marked_by = '债务科 · 复核员',
    r.case_marked_at = DATE_ADD(COALESCE(r.archived_time, NOW()), INTERVAL 2 HOUR)
WHERE r.status = 'ARCHIVED' AND r.case_flag = 0;
