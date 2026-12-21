-- ============================================================
-- V17 演示报告数据修正
-- 说明：V16 首发版本的演示报告在取数时先取 6 行再关联项目/任务，
--       若最近项目缺少关联数据会被丢弃，导致已归档报告缺失；
--       同时报告编号未包含轮次，同一项目多轮执行会冲突。
--       本迁移清理旧格式演示报告并按修正后的口径重建，可重复执行。
-- ============================================================

DELETE ri FROM biz_audit_report_item ri
JOIN biz_audit_report r ON r.id = ri.report_id
WHERE r.generated_name = '系统生成' AND r.report_no NOT LIKE '%-R%';

DELETE FROM biz_audit_report
WHERE generated_name = '系统生成' AND report_no NOT LIKE '%-R%';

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

UPDATE biz_audit_report
SET finalized_by = 1, finalized_name = '债务科 · 复核员',
    finalized_time = DATE_ADD(COALESCE(generated_time, NOW()), INTERVAL 20 MINUTE)
WHERE status IN ('FINAL', 'ARCHIVED') AND finalized_time IS NULL;

UPDATE biz_audit_report
SET archived_by = 1, archived_name = '债务科 · 档案管理员',
    archived_time = DATE_ADD(COALESCE(finalized_time, generated_time, NOW()), INTERVAL 1 DAY)
WHERE status = 'ARCHIVED' AND archived_time IS NULL;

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
