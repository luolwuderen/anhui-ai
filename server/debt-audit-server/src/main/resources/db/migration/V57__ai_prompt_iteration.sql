-- ============================================================
-- V57 三期提示词迭代（T11-03）
-- 1. 场景提示词版本表：纳管 QA / INDICATOR（单条、批量）/ RULE 的真实调用提示词
-- 2. A/B 对比批次与明细：试跑对比（含思考开关）与 RAG 问题集批量对比
-- 3. 字典、菜单与权限
-- 说明：脚本可重复执行；内置 v1 已发布版本与代码内置默认提示词完全一致，运行行为不变
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_ai_prompt (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    scene         VARCHAR(32)  NOT NULL COMMENT '调用场景，字典 ai_scene',
    variant       VARCHAR(20)  NOT NULL DEFAULT 'DEFAULT' COMMENT '场景内变体 DEFAULT/SINGLE/BATCH',
    version       INT          NOT NULL COMMENT '同场景同变体内版本号，从 1 递增',
    system_prompt TEXT         NOT NULL COMMENT '系统提示词',
    user_template TEXT         NOT NULL COMMENT '用户提示词模板，用 {{变量}} 占位',
    variables     VARCHAR(200) NOT NULL DEFAULT '' COMMENT '用户模板占位符，逗号分隔',
    status        VARCHAR(20)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PUBLISHED/ARCHIVED',
    builtin       TINYINT      NOT NULL DEFAULT 0 COMMENT '是否内置纳管版本',
    remark        VARCHAR(300)          DEFAULT NULL,
    operator      VARCHAR(64)           DEFAULT NULL,
    publish_time  DATETIME              DEFAULT NULL,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_prompt_scene_variant_version (scene, variant, version),
    KEY idx_ai_prompt_scene_status (scene, variant, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '场景提示词版本';

CREATE TABLE IF NOT EXISTS biz_ai_prompt_ab (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    ab_no                 VARCHAR(40)  NOT NULL COMMENT '对比批次号',
    mode                  VARCHAR(10)  NOT NULL COMMENT 'TRIAL 试跑对比 / BATCH 问题集批量',
    scene                 VARCHAR(32)  NOT NULL,
    variant               VARCHAR(20)  NOT NULL DEFAULT 'DEFAULT',
    base_prompt_id        BIGINT                DEFAULT NULL,
    base_version          INT                   DEFAULT NULL,
    base_thinking         TINYINT      NOT NULL DEFAULT 0,
    target_prompt_id      BIGINT                DEFAULT NULL,
    target_version        INT                   DEFAULT NULL,
    target_thinking       TINYINT      NOT NULL DEFAULT 0,
    input_json            TEXT                  DEFAULT NULL COMMENT '试跑输入变量快照',
    case_total            INT          NOT NULL DEFAULT 0,
    base_keyword_rate     DECIMAL(6, 4)         DEFAULT NULL COMMENT '基准侧要点覆盖率（批量）',
    target_keyword_rate   DECIMAL(6, 4)         DEFAULT NULL,
    base_full_hit_count   INT          NOT NULL DEFAULT 0 COMMENT '基准侧完整命中题数',
    target_full_hit_count INT          NOT NULL DEFAULT 0,
    base_refusal_count    INT          NOT NULL DEFAULT 0 COMMENT '基准侧拒答题数',
    target_refusal_count  INT          NOT NULL DEFAULT 0,
    base_latency_ms       INT          NOT NULL DEFAULT 0 COMMENT '平均耗时（毫秒）',
    target_latency_ms     INT          NOT NULL DEFAULT 0,
    base_total_tokens     INT          NOT NULL DEFAULT 0 COMMENT '平均总 token',
    target_total_tokens   INT          NOT NULL DEFAULT 0,
    base_reasoning_tokens INT          NOT NULL DEFAULT 0 COMMENT '平均思考 token',
    target_reasoning_tokens INT        NOT NULL DEFAULT 0,
    notice                VARCHAR(300)          DEFAULT NULL,
    operator              VARCHAR(64)           DEFAULT NULL,
    create_time           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finish_time           DATETIME              DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_prompt_ab_no (ab_no),
    KEY idx_ai_prompt_ab_time (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '提示词 A/B 对比批次';

CREATE TABLE IF NOT EXISTS biz_ai_prompt_ab_detail (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    ab_id               BIGINT       NOT NULL,
    case_id             BIGINT                DEFAULT NULL COMMENT 'RAG 评测问题ID；试跑为空',
    question            VARCHAR(500)          DEFAULT NULL COMMENT '问题快照；试跑为输入摘要',
    expected_keywords   VARCHAR(500)          DEFAULT NULL,
    base_output         MEDIUMTEXT            DEFAULT NULL COMMENT '基准侧输出（截断存储）',
    base_hit_keywords   INT          NOT NULL DEFAULT 0,
    base_keyword_total  INT          NOT NULL DEFAULT 0,
    base_refused        TINYINT      NOT NULL DEFAULT 0,
    base_latency_ms     INT          NOT NULL DEFAULT 0,
    base_total_tokens   INT          NOT NULL DEFAULT 0,
    base_reasoning_tokens INT        NOT NULL DEFAULT 0,
    target_output       MEDIUMTEXT            DEFAULT NULL,
    target_hit_keywords INT          NOT NULL DEFAULT 0,
    target_keyword_total INT         NOT NULL DEFAULT 0,
    target_refused      TINYINT      NOT NULL DEFAULT 0,
    target_latency_ms   INT          NOT NULL DEFAULT 0,
    target_total_tokens INT          NOT NULL DEFAULT 0,
    target_reasoning_tokens INT      NOT NULL DEFAULT 0,
    create_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_ai_prompt_ab_detail_ab (ab_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '提示词 A/B 对比明细';

-- ============================================================
-- 字典
-- ============================================================
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('ai_prompt_status', '提示词版本状态', 1),
('ai_prompt_variant', '提示词场景变体', 1),
('ai_prompt_mode', '提示词对比方式', 1);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'ai_prompt_status', 'DRAFT', '草稿', 1, 1, '可编辑，未生效' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'ai_prompt_status' AND code = 'DRAFT');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'ai_prompt_status', 'PUBLISHED', '已发布', 2, 1, '当前生效版本' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'ai_prompt_status' AND code = 'PUBLISHED');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'ai_prompt_status', 'ARCHIVED', '已归档', 3, 1, '历史版本，可复制复用' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'ai_prompt_status' AND code = 'ARCHIVED');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'ai_prompt_variant', 'DEFAULT', '通用', 1, 1, '场景默认提示词' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'ai_prompt_variant' AND code = 'DEFAULT');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'ai_prompt_variant', 'SINGLE', '单条提取', 2, 1, '单指标结构化提取' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'ai_prompt_variant' AND code = 'SINGLE');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'ai_prompt_variant', 'BATCH', '批量提取', 3, 1, '多指标一次性提取' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'ai_prompt_variant' AND code = 'BATCH');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'ai_prompt_mode', 'TRIAL', '试跑对比', 1, 1, '手工输入，人工判读输出' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'ai_prompt_mode' AND code = 'TRIAL');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'ai_prompt_mode', 'BATCH', '问题集批量', 2, 1, 'RAG 问题集批量问答并按要点统计' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'ai_prompt_mode' AND code = 'BATCH');

-- ============================================================
-- 内置提示词 v1（与代码内置默认完全一致，避免上线后行为变化）
-- ============================================================
INSERT INTO biz_ai_prompt (scene, variant, version, system_prompt, user_template, variables, status, builtin, remark, publish_time)
SELECT 'QA', 'DEFAULT', 1,
       '你是专项债券项目审核助手。只能依据给定的知识库资料片段回答，资料未覆盖的内容必须明确答复“资料未提及”，不得编造数据、页码、文号或结论；回答控制在 300 字内，并用 [序号] 标注依据片段。',
       '知识库资料片段：\n{{context}}\n问题：{{query}}',
       'query,context', 'PUBLISHED', 1, '内置默认：审计助手问答', CURRENT_TIMESTAMP
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM biz_ai_prompt WHERE scene = 'QA' AND variant = 'DEFAULT' AND version = 1);

INSERT INTO biz_ai_prompt (scene, variant, version, system_prompt, user_template, variables, status, builtin, remark, publish_time)
SELECT 'INDICATOR', 'SINGLE', 1,
       '你是专项债券项目审核专家。请从给定材料片段中提取指定指标值，只输出 JSON，不要输出其他内容：{"value":"提取值，未取到留空字符串","basis":"支撑该值的原文依据片段，逐字摘录","page":页码整数，未定位填0,"confidence":0.0到1.0之间的置信度,"found":true或false}',
       '材料名称：{{docName}}\n指标名称：{{indicator}}\n提取要求：{{requirement}}\n材料片段：\n{{context}}',
       'docName,indicator,requirement,context', 'PUBLISHED', 1, '内置默认：单指标结构化提取', CURRENT_TIMESTAMP
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM biz_ai_prompt WHERE scene = 'INDICATOR' AND variant = 'SINGLE' AND version = 1);

INSERT INTO biz_ai_prompt (scene, variant, version, system_prompt, user_template, variables, status, builtin, remark, publish_time)
SELECT 'INDICATOR', 'BATCH', 1,
       '你是专项债券项目审核专家。请从给定材料片段中一次性提取多个指标值，只输出 JSON 对象，键为指标编号，值为 {"value":"...","basis":"...","page":0,"confidence":0.0,"found":true}，不要输出其他内容。',
       '材料片段：\n{{context}}\n待提取指标：\n{{indicators}}',
       'context,indicators', 'PUBLISHED', 1, '内置默认：多指标批量提取', CURRENT_TIMESTAMP
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM biz_ai_prompt WHERE scene = 'INDICATOR' AND variant = 'BATCH' AND version = 1);

INSERT INTO biz_ai_prompt (scene, variant, version, system_prompt, user_template, variables, status, builtin, remark, publish_time)
SELECT 'RULE', 'DEFAULT', 1,
       '你是专项债券项目审核专家。依据给定规则研判材料文本，只输出 JSON，不要输出其他内容：{"conclusion":"PASS|FAIL|INSUFFICIENT","basis":"判定依据与原文摘录","confidence":0.0}',
       '规则编号：{{code}}\n规则名称：{{name}}\n评审内容：{{content}}\n待判定文本：\n{{text}}',
       'code,name,content,text', 'PUBLISHED', 1, '内置默认：AI 规则研判', CURRENT_TIMESTAMP
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM biz_ai_prompt WHERE scene = 'RULE' AND variant = 'DEFAULT' AND version = 1);

-- ============================================================
-- 菜单：AI 运营 / 提示词迭代
-- ============================================================
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(95, 90, '提示词迭代', 'C', '/ai/prompt-iteration', 'ai/promptIteration', 'ai:prompt:view', NULL, 5, 1, 1),
(9501, 95, '维护提示词', 'B', NULL, NULL, 'ai:prompt:manage', NULL, 1, 0, 1),
(9502, 95, '执行提示词对比', 'B', NULL, NULL, 'ai:prompt:run', NULL, 2, 0, 1);

-- 角色授权：三类管理员可查看；维护与执行限系统管理员、安全管理员
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 95), (1, 9501), (1, 9502),
(2, 95), (2, 9501), (2, 9502),
(3, 95);
