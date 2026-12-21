-- ============================================================
-- V12 指标库与指标提取
-- 1. 指标树（一级分类 / 二级指标）与配置项
-- 2. 指标同义词组与同义词词条
-- 3. 指标值（轮次 / 来源片段 / 置信度 / 未取到原因）与人工修正留痕
-- 4. 指标评测结果
-- 5. 枚举字典、菜单按钮权限、35 项指标与演示数据
-- 全部采用可重复执行写法
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_indicator (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    parent_id      BIGINT       NOT NULL DEFAULT 0 COMMENT '上级指标ID（一级分类为0）',
    level          INT          NOT NULL DEFAULT 2 COMMENT '1=一级分类 2=二级指标',
    category       VARCHAR(20)  NOT NULL COMMENT 'IMPL/FIN/LAW/UNIT',
    code           VARCHAR(40)  NOT NULL COMMENT '指标编码（一级为分类前缀）',
    short_code     VARCHAR(20)           DEFAULT NULL COMMENT '二级指标短码 A01',
    name           VARCHAR(120) NOT NULL COMMENT '指标名称',
    extract_mode   VARCHAR(20)           DEFAULT NULL COMMENT 'LLM/SQL',
    status         VARCHAR(20)  NOT NULL DEFAULT 'DRAFT' COMMENT 'ENABLED/DISABLED/DRAFT',
    fragment_mode  VARCHAR(20)           DEFAULT NULL COMMENT 'KB/LONG_TEXT/SEAL',
    api_key_type   VARCHAR(120)          DEFAULT NULL COMMENT 'API-KEY 类型（只读）',
    prompt_segment TEXT                  DEFAULT NULL COMMENT 'AI 指标片段提示词',
    prompt_extract TEXT                  DEFAULT NULL COMMENT 'AI 指标提取提示词',
    field_name     VARCHAR(80)           DEFAULT NULL COMMENT '指标字段（SQL 提取）',
    sql_text       VARCHAR(500)          DEFAULT NULL COMMENT 'SQL 取数语句',
    doc_name       VARCHAR(120)          DEFAULT NULL COMMENT '材料名称',
    referenced     INT          NOT NULL DEFAULT 0 COMMENT '是否被流程引用 0/1',
    sort_no        INT          NOT NULL DEFAULT 0,
    remark         VARCHAR(300)          DEFAULT NULL,
    created_by     VARCHAR(64)           DEFAULT NULL,
    updated_by     VARCHAR(64)           DEFAULT NULL,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_indicator_code (code),
    KEY idx_indicator_parent (parent_id),
    KEY idx_indicator_category (category)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '指标库';

CREATE TABLE IF NOT EXISTS biz_indicator_synonym (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    indicator_id   BIGINT       NOT NULL COMMENT '关联指标ID',
    indicator_code VARCHAR(40)  NOT NULL COMMENT '指标编码',
    indicator_name VARCHAR(120) NOT NULL COMMENT '指标名称',
    category       VARCHAR(40)           DEFAULT NULL COMMENT '一级分类名称',
    status         VARCHAR(20)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED/DISABLED',
    word_count     INT          NOT NULL DEFAULT 0,
    scope          VARCHAR(200)          DEFAULT NULL COMMENT '生效范围',
    operator       VARCHAR(64)           DEFAULT NULL COMMENT '操作人',
    remark         VARCHAR(300)          DEFAULT NULL,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_syn_indicator (indicator_id),
    KEY idx_syn_code (indicator_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '指标同义词组';

CREATE TABLE IF NOT EXISTS biz_indicator_synonym_word (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    group_id    BIGINT       NOT NULL COMMENT '同义词组ID',
    word        VARCHAR(120) NOT NULL COMMENT '同义词词条',
    sort_no     INT          NOT NULL DEFAULT 0,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_syn_word (group_id, word),
    KEY idx_syn_word_group (group_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '指标同义词词条';

CREATE TABLE IF NOT EXISTS biz_indicator_value (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    run_id          BIGINT                DEFAULT NULL COMMENT '执行批次ID（可为空）',
    project_id      BIGINT                DEFAULT NULL COMMENT '项目ID',
    project_code    VARCHAR(40)           DEFAULT NULL COMMENT '项目编码',
    project_name    VARCHAR(200)          DEFAULT NULL COMMENT '项目名称',
    indicator_id    BIGINT       NOT NULL COMMENT '指标ID',
    indicator_code  VARCHAR(40)  NOT NULL COMMENT '指标编码',
    indicator_name  VARCHAR(120) NOT NULL COMMENT '指标名称',
    round_no        INT          NOT NULL DEFAULT 1 COMMENT '提取轮次',
    value_text      VARCHAR(500)          DEFAULT NULL COMMENT '提取值',
    unit            VARCHAR(40)           DEFAULT NULL COMMENT '单位',
    source_doc      VARCHAR(200)          DEFAULT NULL COMMENT '来源文档',
    source_page     INT                   DEFAULT NULL COMMENT '来源页码',
    source_fragment TEXT                  DEFAULT NULL COMMENT '来源片段',
    confidence      DECIMAL(5, 4)         DEFAULT NULL COMMENT '置信度',
    missing_reason  VARCHAR(300)          DEFAULT NULL COMMENT '未取到原因',
    corrected       INT          NOT NULL DEFAULT 0 COMMENT '是否人工修正 0/1',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_ind_value_project (project_id),
    KEY idx_ind_value_indicator (indicator_id),
    KEY idx_ind_value_round (round_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '指标值';

CREATE TABLE IF NOT EXISTS biz_indicator_value_log (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    value_id     BIGINT       NOT NULL COMMENT '指标值ID',
    round_no     INT          NOT NULL DEFAULT 1,
    before_value VARCHAR(500)          DEFAULT NULL,
    after_value  VARCHAR(500)          DEFAULT NULL,
    reason       VARCHAR(300)          DEFAULT NULL,
    operator     VARCHAR(64)           DEFAULT NULL,
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_ind_value_log (value_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '指标值人工修正留痕';

CREATE TABLE IF NOT EXISTS biz_indicator_eval (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    batch_no       VARCHAR(40)  NOT NULL COMMENT '评测批次',
    indicator_id   BIGINT       NOT NULL,
    indicator_code VARCHAR(40)  NOT NULL,
    indicator_name VARCHAR(120) NOT NULL,
    sample_total   INT          NOT NULL DEFAULT 0 COMMENT '样本数',
    hit_count      INT          NOT NULL DEFAULT 0 COMMENT '取到次数',
    miss_count     INT          NOT NULL DEFAULT 0 COMMENT '漏取次数',
    accuracy       DECIMAL(6, 4)         DEFAULT NULL COMMENT '逐指标准确率',
    miss_rate      DECIMAL(6, 4)         DEFAULT NULL COMMENT '漏取率',
    eval_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_ind_eval_batch (batch_no),
    KEY idx_ind_eval_indicator (indicator_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '指标评测结果';

-- ============================================================
-- 枚举字典（页面下拉统一从字典接口获取）
-- ============================================================
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('indicator_extract_mode', '指标提取方式', 1),
('indicator_status', '指标状态', 1),
('indicator_fragment_mode', '指标片段提取方式', 1),
('indicator_synonym_status', '指标同义词状态', 1);

INSERT IGNORE INTO sys_dict_item (type_code, code, name, sort, status, remark) VALUES
('indicator_extract_mode', 'LLM', '大模型提取', 1, 1, '从非结构化材料中抽取'),
('indicator_extract_mode', 'SQL', 'SQL提取', 2, 1, '从项目信息表取数'),
('indicator_status', 'ENABLED', '启用', 1, 1, '参与指标提取'),
('indicator_status', 'DISABLED', '停用', 2, 1, '不参与新的提取'),
('indicator_status', 'DRAFT', '草稿', 3, 1, '配置未完成，不可被流程引用'),
('indicator_fragment_mode', 'KB', '知识库检索', 1, 1, NULL),
('indicator_fragment_mode', 'LONG_TEXT', '长文本检索', 2, 1, NULL),
('indicator_fragment_mode', 'SEAL', '印章识别', 3, 1, NULL),
('indicator_synonym_status', 'ENABLED', '启用', 1, 1, NULL),
('indicator_synonym_status', 'DISABLED', '停用', 2, 1, NULL);

-- ============================================================
-- 菜单与按钮权限
-- ============================================================
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(18, 0, '指标库管理', 'M', '/indicator-root', NULL, NULL, 'DataAnalysis', 28, 1, 1),
(181, 18, '指标库维护', 'C', '/indicator', 'indicator/index', 'indicator:list', NULL, 1, 1, 1),
(182, 18, '指标同义词库', 'C', '/indicator/synonyms', 'indicator/synonyms', 'indicator:syn', NULL, 2, 1, 1),
(18101, 181, '新增指标', 'B', NULL, NULL, 'indicator:create', NULL, 1, 0, 1),
(18102, 181, '修改指标', 'B', NULL, NULL, 'indicator:update', NULL, 2, 0, 1),
(18103, 181, '删除指标', 'B', NULL, NULL, 'indicator:delete', NULL, 3, 0, 1),
(18104, 181, '启用停用指标', 'B', NULL, NULL, 'indicator:status', NULL, 4, 0, 1),
(18105, 181, '调整指标归属', 'B', NULL, NULL, 'indicator:move', NULL, 5, 0, 1),
(18106, 181, '导入指标', 'B', NULL, NULL, 'indicator:import', NULL, 6, 0, 1),
(18107, 181, '指标试提取', 'B', NULL, NULL, 'indicator:test', NULL, 7, 0, 1),
(18201, 182, '新增词组', 'B', NULL, NULL, 'indicator:syn:create', NULL, 1, 0, 1),
(18202, 182, '修改词组', 'B', NULL, NULL, 'indicator:syn:update', NULL, 2, 0, 1),
(18203, 182, '删除词组', 'B', NULL, NULL, 'indicator:syn:delete', NULL, 3, 0, 1),
(18204, 182, '启用停用词组', 'B', NULL, NULL, 'indicator:syn:status', NULL, 4, 0, 1),
(18205, 182, '同义词试算', 'B', NULL, NULL, 'indicator:syn:test', NULL, 5, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 18), (1, 181), (1, 182),
(1, 18101), (1, 18102), (1, 18103), (1, 18104), (1, 18105), (1, 18106), (1, 18107),
(1, 18201), (1, 18202), (1, 18203), (1, 18204), (1, 18205),
(4, 18), (4, 181), (4, 182),
(4, 18101), (4, 18102), (4, 18103), (4, 18104), (4, 18105), (4, 18106), (4, 18107),
(4, 18201), (4, 18202), (4, 18203), (4, 18204), (4, 18205);

-- ============================================================
-- 一级分类（固定 4 类）
-- ============================================================
INSERT IGNORE INTO biz_indicator
(id, parent_id, level, category, code, short_code, name, status, doc_name, sort_no, remark)
VALUES
(1801, 0, 1, 'IMPL', 'IMPL', 'IMPL', '实施方案指标', 'ENABLED', '《实施方案》', 1, '从项目实施方案中提取的要素指标'),
(1802, 0, 1, 'FIN', 'FIN', 'FIN', '财评报告指标', 'ENABLED', '《财务评价报告》', 2, '从财务评价报告中提取的要素指标'),
(1803, 0, 1, 'LAW', 'LAW', 'LAW', '法律意见书指标', 'ENABLED', '《法律意见书》', 3, '从法律意见书中提取的要素指标'),
(1804, 0, 1, 'UNIT', 'UNIT', 'UNIT', '单位填报数据指标', 'ENABLED', '《项目信息表》', 4, '从项目信息表取数的填报指标');

-- ============================================================
-- 35 项二级指标
-- ============================================================
INSERT INTO biz_indicator
(parent_id, level, category, code, short_code, name, extract_mode, status, fragment_mode,
 api_key_type, prompt_segment, prompt_extract, field_name, sql_text, doc_name, referenced, sort_no,
 created_by, updated_by)
SELECT p.id, 2, d.cat, CONCAT(d.prefix, '-', d.short_code), d.short_code, d.name,
       IF(d.cat = 'UNIT', 'SQL', 'LLM'), d.status,
       IF(d.cat = 'UNIT', NULL, d.frag),
       IF(d.cat = 'UNIT', NULL, '按所选模型服务配置'),
       IF(d.cat = 'UNIT', NULL,
          CONCAT('请从', d.doc, '中定位并摘录与「', d.name, '」直接相关的原文片段，输出片段原文及其所在章节位置。')),
       IF(d.cat = 'UNIT', NULL,
          CONCAT('基于上述片段，提取「', d.name, '」字段值。要求：与原文完全一致，不得改写；以 JSON 输出 {"指标":"',
                 d.name, '","值":"...","依据片段":"..."}。')),
       IF(d.cat = 'UNIT', d.field_name, NULL),
       IF(d.cat = 'UNIT', CONCAT('SELECT ', d.col_name, ' FROM t_project_info WHERE project_code = :code'), NULL),
       d.doc, d.referenced, d.sort_no, '李晨霞', '李晨霞'
FROM (
    SELECT 'IMPL' AS cat, 'IMPL' AS prefix, 'A01' AS short_code, '项目名称' AS name, '知识库检索' AS frag, 'ENABLED' AS status, 1 AS referenced, '《实施方案》' AS doc, 1 AS sort_no, NULL AS field_name, NULL AS col_name
    UNION ALL SELECT 'IMPL', 'IMPL', 'A02', '业主单位', '知识库检索', 'ENABLED', 1, '《实施方案》', 2, NULL, NULL
    UNION ALL SELECT 'IMPL', 'IMPL', 'A03', '主管部门', '知识库检索', 'ENABLED', 1, '《实施方案》', 3, NULL, NULL
    UNION ALL SELECT 'IMPL', 'IMPL', 'A04', '项目总投资', '知识库检索', 'ENABLED', 1, '《实施方案》', 4, NULL, NULL
    UNION ALL SELECT 'IMPL', 'IMPL', 'A05', '专项债券申请总金额', '知识库检索', 'ENABLED', 1, '《实施方案》', 5, NULL, NULL
    UNION ALL SELECT 'IMPL', 'IMPL', 'A06', '本年度申请发行债券金额', '知识库检索', 'ENABLED', 1, '《实施方案》', 6, NULL, NULL
    UNION ALL SELECT 'IMPL', 'IMPL', 'A07', '项目收入描述', '长文本检索', 'DRAFT', 0, '《实施方案》', 7, NULL, NULL
    UNION ALL SELECT 'IMPL', 'IMPL', 'A08', '项目实施方案规范', '长文本检索', 'ENABLED', 1, '《实施方案》', 8, NULL, NULL
    UNION ALL SELECT 'FIN', 'FIN', 'B01', '项目名称', '知识库检索', 'ENABLED', 1, '《财务评价报告》', 1, NULL, NULL
    UNION ALL SELECT 'FIN', 'FIN', 'B02', '业主单位', '知识库检索', 'ENABLED', 1, '《财务评价报告》', 2, NULL, NULL
    UNION ALL SELECT 'FIN', 'FIN', 'B03', '主管部门', '知识库检索', 'ENABLED', 1, '《财务评价报告》', 3, NULL, NULL
    UNION ALL SELECT 'FIN', 'FIN', 'B04', '项目总投资', '知识库检索', 'ENABLED', 1, '《财务评价报告》', 4, NULL, NULL
    UNION ALL SELECT 'FIN', 'FIN', 'B05', '专项债券申请总金额', '知识库检索', 'ENABLED', 1, '《财务评价报告》', 5, NULL, NULL
    UNION ALL SELECT 'FIN', 'FIN', 'B06', '本年度申请发行债券金额', '知识库检索', 'ENABLED', 1, '《财务评价报告》', 6, NULL, NULL
    UNION ALL SELECT 'FIN', 'FIN', 'B07', '是否包含项目收入描述', '长文本检索', 'DISABLED', 0, '《财务评价报告》', 7, NULL, NULL
    UNION ALL SELECT 'FIN', 'FIN', 'B08', '项目收入描述', '长文本检索', 'ENABLED', 1, '《财务评价报告》', 8, NULL, NULL
    UNION ALL SELECT 'FIN', 'FIN', 'B09', '资金来源描述', '长文本检索', 'DISABLED', 0, '《财务评价报告》', 9, NULL, NULL
    UNION ALL SELECT 'FIN', 'FIN', 'B10', '本息覆盖倍数', '知识库检索', 'ENABLED', 1, '《财务评价报告》', 10, NULL, NULL
    UNION ALL SELECT 'FIN', 'FIN', 'B11', '财评报告规范', '长文本检索', 'ENABLED', 1, '《财务评价报告》', 11, NULL, NULL
    UNION ALL SELECT 'LAW', 'LAW', 'C01', '项目名称', '知识库检索', 'ENABLED', 1, '《法律意见书》', 1, NULL, NULL
    UNION ALL SELECT 'LAW', 'LAW', 'C02', '项目总投资', '知识库检索', 'ENABLED', 1, '《法律意见书》', 2, NULL, NULL
    UNION ALL SELECT 'LAW', 'LAW', 'C03', '专项债券申请总金额', '知识库检索', 'ENABLED', 1, '《法律意见书》', 3, NULL, NULL
    UNION ALL SELECT 'LAW', 'LAW', 'C04', '本年度申请发行债券金额', '知识库检索', 'ENABLED', 1, '《法律意见书》', 4, NULL, NULL
    UNION ALL SELECT 'UNIT', 'UNIT', 'D01', '项目名称', NULL, 'ENABLED', 1, '《项目信息表》', 1, 't_project_name', 'project_name'
    UNION ALL SELECT 'UNIT', 'UNIT', 'D02', '项目总投资', NULL, 'ENABLED', 1, '《项目信息表》', 2, 't_project_total_invest', 'total_invest'
    UNION ALL SELECT 'UNIT', 'UNIT', 'D03', '专项债券申请总金额', NULL, 'ENABLED', 1, '《项目信息表》', 3, 't_project_bond_apply_amount', 'bond_apply_amount'
    UNION ALL SELECT 'UNIT', 'UNIT', 'D04', '本年度申请发行债券金额', NULL, 'ENABLED', 1, '《项目信息表》', 4, 't_project_year_bond_amount', 'year_bond_amount'
    UNION ALL SELECT 'UNIT', 'UNIT', 'D05', '项目建设状态', NULL, 'ENABLED', 1, '《项目信息表》', 5, 't_project_build_status', 'build_status'
    UNION ALL SELECT 'UNIT', 'UNIT', 'D06', '开工日期', NULL, 'ENABLED', 1, '《项目信息表》', 6, 't_project_start_date', 'start_date'
    UNION ALL SELECT 'UNIT', 'UNIT', 'D07', '主管部门立项审批状态', NULL, 'ENABLED', 1, '《项目信息表》', 7, 't_project_approve_status', 'approve_status'
    UNION ALL SELECT 'UNIT', 'UNIT', 'D08', '建设用地许可证', NULL, 'ENABLED', 1, '《项目信息表》', 8, 't_project_land_permit', 'land_permit'
    UNION ALL SELECT 'UNIT', 'UNIT', 'D09', '建设工程规划许可证', NULL, 'ENABLED', 1, '《项目信息表》', 9, 't_project_plan_permit', 'plan_permit'
    UNION ALL SELECT 'UNIT', 'UNIT', 'D10', '建设工程施工许可证', NULL, 'ENABLED', 1, '《项目信息表》', 10, 't_project_construct_permit', 'construct_permit'
    UNION ALL SELECT 'UNIT', 'UNIT', 'D11', '国有土地使用证或不动产权证', NULL, 'ENABLED', 1, '《项目信息表》', 11, 't_project_land_cert', 'land_cert'
    UNION ALL SELECT 'UNIT', 'UNIT', 'D12', '建设内容', NULL, 'DRAFT', 0, '《项目信息表》', 12, 't_project_build_content', 'build_content'
) d
JOIN biz_indicator p ON p.level = 1 AND p.category = d.cat
WHERE NOT EXISTS (SELECT 1 FROM biz_indicator x WHERE x.code = CONCAT(d.prefix, '-', d.short_code));

-- ============================================================
-- 演示数据：指标同义词组（9 组）
-- ============================================================
INSERT INTO biz_indicator_synonym
(indicator_id, indicator_code, indicator_name, category, status, word_count, scope, operator, remark)
SELECT i.id, i.code, i.name, p.name, d.status, 0, d.scope, d.operator, d.remark
FROM (
    SELECT 'IMPL-A04' AS code, 'ENABLED' AS status, '指标提取,规则判定,报告展示' AS scope, '李晨霞' AS operator, NULL AS remark
    UNION ALL SELECT 'IMPL-A05', 'ENABLED', '指标提取,规则判定', '李晨霞', NULL
    UNION ALL SELECT 'IMPL-A06', 'DISABLED', '指标提取,规则判定', '王工', NULL
    UNION ALL SELECT 'IMPL-A08', 'ENABLED', '指标提取,规则判定,报告展示', '李晨霞', NULL
    UNION ALL SELECT 'FIN-B10', 'ENABLED', '指标提取,规则判定', '张审核', NULL
    UNION ALL SELECT 'UNIT-D12', 'ENABLED', '指标提取', '王工', NULL
    UNION ALL SELECT 'IMPL-A02', 'ENABLED', '指标提取,规则判定,报告展示', '李晨霞', NULL
    UNION ALL SELECT 'IMPL-A03', 'ENABLED', '指标提取,规则判定', '王工', NULL
    UNION ALL SELECT 'IMPL-A01', 'ENABLED', '指标提取,规则判定,报告展示', '张审核', NULL
) d
JOIN biz_indicator i ON i.code = d.code
JOIN biz_indicator p ON p.id = i.parent_id
WHERE NOT EXISTS (SELECT 1 FROM biz_indicator_synonym s WHERE s.indicator_id = i.id);

INSERT INTO biz_indicator_synonym_word (group_id, word, sort_no)
SELECT s.id, d.word, d.sort_no
FROM (
    SELECT 'IMPL-A04' AS code, '项目总投资' AS word, 1 AS sort_no
    UNION ALL SELECT 'IMPL-A04', '总投资', 2
    UNION ALL SELECT 'IMPL-A04', '概算总投资', 3
    UNION ALL SELECT 'IMPL-A04', '总投资额', 4
    UNION ALL SELECT 'IMPL-A04', '工程总投资', 5
    UNION ALL SELECT 'IMPL-A05', '专项债券申请总金额', 1
    UNION ALL SELECT 'IMPL-A05', '债券申请金额', 2
    UNION ALL SELECT 'IMPL-A05', '申请债券资金', 3
    UNION ALL SELECT 'IMPL-A05', '拟申请专项债券', 4
    UNION ALL SELECT 'IMPL-A06', '本年度申请发行债券金额', 1
    UNION ALL SELECT 'IMPL-A06', '本年度发行金额', 2
    UNION ALL SELECT 'IMPL-A06', '本年申请债券金额', 3
    UNION ALL SELECT 'IMPL-A08', '项目实施方案规范', 1
    UNION ALL SELECT 'IMPL-A08', '实施方案规范', 2
    UNION ALL SELECT 'IMPL-A08', '实施方案完整性', 3
    UNION ALL SELECT 'FIN-B10', '本息覆盖倍数', 1
    UNION ALL SELECT 'FIN-B10', '覆盖倍数', 2
    UNION ALL SELECT 'FIN-B10', '本息覆盖倍率', 3
    UNION ALL SELECT 'UNIT-D12', '建设内容', 1
    UNION ALL SELECT 'UNIT-D12', '主要建设内容', 2
    UNION ALL SELECT 'UNIT-D12', '建设规模及内容', 3
    UNION ALL SELECT 'IMPL-A02', '业主单位', 1
    UNION ALL SELECT 'IMPL-A02', '项目单位', 2
    UNION ALL SELECT 'IMPL-A02', '建设单位', 3
    UNION ALL SELECT 'IMPL-A02', '项目实施单位', 4
    UNION ALL SELECT 'IMPL-A03', '主管部门', 1
    UNION ALL SELECT 'IMPL-A03', '行业主管部门', 2
    UNION ALL SELECT 'IMPL-A03', '项目主管部门', 3
    UNION ALL SELECT 'IMPL-A01', '项目名称', 1
    UNION ALL SELECT 'IMPL-A01', '工程名称', 2
    UNION ALL SELECT 'IMPL-A01', '建设项目名称', 3
) d
JOIN biz_indicator_synonym s ON s.indicator_code = d.code
WHERE NOT EXISTS (SELECT 1 FROM biz_indicator_synonym_word w WHERE w.group_id = s.id AND w.word = d.word);

UPDATE biz_indicator_synonym s
SET s.word_count = (SELECT COUNT(*) FROM biz_indicator_synonym_word w WHERE w.group_id = s.id);

-- ============================================================
-- 演示数据：指标值（未取到样例 + 已取到样例）
-- ============================================================
INSERT INTO biz_indicator_value
(run_id, project_id, project_code, project_name, indicator_id, indicator_code, indicator_name,
 round_no, value_text, unit, source_doc, source_page, source_fragment, confidence, missing_reason, corrected)
SELECT NULL, p.id, p.project_code, p.project_name, i.id, i.code, i.name,
       d_code.round_no, d_code.value_text, d_code.unit, d_code.source_doc, d_code.source_page, d_code.source_fragment, d_code.confidence, d_code.missing_reason, 0
FROM biz_project p
JOIN (
    SELECT 'IMPL-A04' AS code, 1 AS round_no, '45,300' AS value_text, '万元' AS unit, '城东产业园区基础设施建设项目实施方案.pdf' AS source_doc, 7 AS source_page,
           '本项目总建筑面积 12.6 万平方米，主要建设标准厂房、研发中心及配套停车位，总投资 45,300 万元。' AS source_fragment,
           0.9600 AS confidence, NULL AS missing_reason
    UNION ALL SELECT 'IMPL-A01', 1, '城东产业园区基础设施建设项目', NULL, '城东产业园区基础设施建设项目实施方案.pdf', 3,
           '项目名称：城东产业园区基础设施建设项目。', 0.9800, NULL
    UNION ALL SELECT 'FIN-B10', 1, '1.26', NULL, '城东产业园区基础设施项目财务评估报告.pdf', 7,
           '经测算，项目本息覆盖倍数为 1.26，高于监管参考线 1.2，项目收益可以覆盖债券本息。', 0.9400, NULL
    UNION ALL SELECT 'IMPL-A07', 1, NULL, NULL, '城东产业园区基础设施建设项目实施方案.pdf', NULL,
           NULL, NULL, '材料中未检索到项目收入描述相关片段'
    UNION ALL SELECT 'FIN-B09', 1, NULL, NULL, '城东产业园区基础设施项目财务评估报告.pdf', NULL,
           NULL, NULL, '材料中未检索到资金来源描述相关片段'
) d_code ON 1 = 1
JOIN biz_indicator i ON i.code = d_code.code
WHERE p.project_code = '3401002026001'
  AND NOT EXISTS (
      SELECT 1 FROM biz_indicator_value v
      WHERE v.project_id = p.id AND v.indicator_id = i.id AND v.round_no = d_code.round_no
  );

-- ============================================================
-- 演示数据：指标评测结果（按指标生成）
-- ============================================================
INSERT INTO biz_indicator_eval
(batch_no, indicator_id, indicator_code, indicator_name, sample_total, hit_count, miss_count, accuracy, miss_rate, eval_time)
SELECT 'EVAL-20261201', i.id, i.code, i.name, 20,
       20 - MOD(i.id, 4), MOD(i.id, 4),
       ROUND((20 - MOD(i.id, 4)) / 20, 4), ROUND(MOD(i.id, 4) / 20, 4),
       '2026-12-01 10:00:00'
FROM biz_indicator i
WHERE i.level = 2
  AND NOT EXISTS (
      SELECT 1 FROM biz_indicator_eval e
      WHERE e.batch_no = 'EVAL-20261201' AND e.indicator_id = i.id
  );
