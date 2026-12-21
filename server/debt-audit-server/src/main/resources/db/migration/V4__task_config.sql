-- ============================================================
-- V4 任务配置：任务扩展配置 + 项目申请金额
-- ============================================================

ALTER TABLE biz_task
    ADD COLUMN config_json TEXT NULL COMMENT '任务扩展配置（页面表单 JSON）' AFTER remark;

ALTER TABLE biz_project
    ADD COLUMN apply_amount DECIMAL(14, 2) NOT NULL DEFAULT 0 COMMENT '申请金额（万元）' AFTER fund_field;

UPDATE biz_project SET apply_amount = 28500 WHERE project_code = '3401002026001';
UPDATE biz_project SET apply_amount = 15200 WHERE project_code = '3401002026002';
UPDATE biz_project SET apply_amount = 42000 WHERE project_code = '3401002026003';
UPDATE biz_project SET apply_amount = 9800  WHERE project_code = '3401002026004';
UPDATE biz_project SET apply_amount = 31500 WHERE project_code = '3401002026005';
UPDATE biz_project SET apply_amount = 12600 WHERE project_code = '3401002026006';
UPDATE biz_project SET apply_amount = 26800 WHERE project_code = '3401002026007';
UPDATE biz_project SET apply_amount = 7400  WHERE project_code = '3401002026008';
