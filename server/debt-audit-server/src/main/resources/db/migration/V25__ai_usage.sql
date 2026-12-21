-- ============================================================
-- V25 模型用量记账（T05-16/T09-16 基础表）
-- 说明：仅新建表与字典，可重复执行
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_ai_usage (
    id                BIGINT      NOT NULL AUTO_INCREMENT,
    scene             VARCHAR(32) NOT NULL COMMENT '调用场景 FRAGMENT/INDICATOR/RULE/RULE_REVIEW/REPORT/QA/SIMILARITY',
    model             VARCHAR(64) NOT NULL COMMENT '实际调用的模型',
    degrade_level     INT         NOT NULL DEFAULT 0 COMMENT '降级层级：0 主模型，依次递增',
    success           TINYINT     NOT NULL DEFAULT 1 COMMENT '是否成功',
    prompt_tokens     INT         NOT NULL DEFAULT 0,
    completion_tokens INT         NOT NULL DEFAULT 0,
    reasoning_tokens  INT         NOT NULL DEFAULT 0 COMMENT '思考 token（计入 completion）',
    total_tokens      INT         NOT NULL DEFAULT 0,
    latency_ms        BIGINT      NOT NULL DEFAULT 0,
    error_code        VARCHAR(32)          DEFAULT NULL COMMENT '失败时的错误码',
    create_time       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_ai_usage_scene_time (scene, create_time),
    KEY idx_ai_usage_model_time (model, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '模型调用用量记账';

INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('ai_scene', '模型调用场景', 1);

INSERT IGNORE INTO sys_dict_item (type_code, code, name, sort, status, remark) VALUES
('ai_scene', 'FRAGMENT', '指标片段召回', 1, 1, 'blue'),
('ai_scene', 'INDICATOR', '指标结构化抽取', 2, 1, 'blue'),
('ai_scene', 'RULE', '规则语义研判', 3, 1, 'green'),
('ai_scene', 'RULE_REVIEW', '高风险规则复核', 4, 1, 'amber'),
('ai_scene', 'REPORT', '审核报告生成', 5, 1, 'blue'),
('ai_scene', 'QA', '审计助手问答', 6, 1, 'green'),
('ai_scene', 'SIMILARITY', '文本相似度比对', 7, 1, 'gray');
