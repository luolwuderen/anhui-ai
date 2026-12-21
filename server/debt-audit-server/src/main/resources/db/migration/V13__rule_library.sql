-- ============================================================
-- V13 规则库与评审执行
-- 1. 规则定义（代码逻辑 / AI 智能体 / 印章识别）与版本留痕
-- 2. 印章规则：应盖公章清单、OCR 检测项、四项判定阈值
-- 3. 规则用例集：正向 / 反向 / 边界 / 依据不足 与回归结果
-- 4. 评审策略：按项目类型 + 资金投向领域组合规则，支持单项目临时取消留痕
-- 5. 结论体系：审核项结论要素、项目结论规则、风险等级映射
-- 6. 枚举字典、菜单按钮权限、演示规则与用例
-- 全部采用可重复执行写法
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_rule (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    code               VARCHAR(40)   NOT NULL COMMENT '规则唯一编号',
    name               VARCHAR(200)  NOT NULL COMMENT '规则名称',
    analysis_type      VARCHAR(20)   NOT NULL DEFAULT 'CONSISTENCY' COMMENT 'CONSISTENCY/COMPLIANCE/RATIONALITY',
    rule_type          VARCHAR(20)   NOT NULL DEFAULT 'CODE' COMMENT 'CODE/AI/SEAL',
    l1                 VARCHAR(80)            DEFAULT NULL COMMENT '规则一级条目',
    l2                 VARCHAR(300)           DEFAULT NULL COMMENT '规则二级条目',
    content            TEXT                   DEFAULT NULL COMMENT '评审内容',
    description        VARCHAR(500)           DEFAULT NULL COMMENT '规则描述',
    project_type       VARCHAR(40)            DEFAULT NULL COMMENT '适用项目类型，空为全部',
    fund_field         VARCHAR(40)            DEFAULT NULL COMMENT '适用资金投向领域，空为全部',
    batch_ver          VARCHAR(40)            DEFAULT NULL COMMENT '批次版本',
    version_no         VARCHAR(20)   NOT NULL DEFAULT 'V1.0' COMMENT '规则版本号',
    owner              VARCHAR(64)            DEFAULT NULL COMMENT '责任人',
    is_key             INT           NOT NULL DEFAULT 0 COMMENT '是否关键项 0/1',
    status             VARCHAR(20)   NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/EFFECTIVE/DISABLED/ARCHIVED',
    expression         VARCHAR(1000)          DEFAULT NULL COMMENT '判定表达式',
    expr_tested        INT           NOT NULL DEFAULT 0 COMMENT '表达式是否测试通过 0/1',
    expr_test_time     DATETIME               DEFAULT NULL,
    expr_test_result   VARCHAR(300)           DEFAULT NULL,
    ai_system_prompt   TEXT                   DEFAULT NULL,
    ai_user_prompt     TEXT                   DEFAULT NULL,
    ai_retry           INT           NOT NULL DEFAULT 1 COMMENT 'AI 解析重试次数',
    ai_min_confidence  DECIMAL(5, 4) NOT NULL DEFAULT 0.7000 COMMENT 'AI 最低置信度',
    seal_doc_scope     VARCHAR(300)           DEFAULT NULL COMMENT '印章识别对象',
    seal_min_confidence DECIMAL(5, 4) NOT NULL DEFAULT 0.8500,
    seal_tilt_max      INT           NOT NULL DEFAULT 15 COMMENT '倾斜角度上限',
    seal_cover_max     INT           NOT NULL DEFAULT 20 COMMENT '遮挡面积上限百分比',
    seal_ocr           INT           NOT NULL DEFAULT 1 COMMENT '章内文字识别 0/1',
    seal_pos           INT           NOT NULL DEFAULT 1 COMMENT '位置校验 0/1',
    seal_abn           INT           NOT NULL DEFAULT 1 COMMENT '异常识别 0/1',
    seal_order         INT           NOT NULL DEFAULT 1 COMMENT '流程完整性 0/1',
    remark             VARCHAR(500)           DEFAULT NULL,
    created_by         VARCHAR(64)            DEFAULT NULL,
    updated_by         VARCHAR(64)            DEFAULT NULL,
    create_time        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_rule_code (code),
    KEY idx_rule_analysis (analysis_type),
    KEY idx_rule_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '评审规则定义';

CREATE TABLE IF NOT EXISTS biz_rule_seal_item (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    rule_id      BIGINT       NOT NULL COMMENT '规则ID',
    doc_name     VARCHAR(40)  NOT NULL COMMENT '所在文档（字典 rule_seal_doc）',
    page_region  VARCHAR(120)          DEFAULT NULL COMMENT '页码 / 区域',
    seal_type    VARCHAR(40)  NOT NULL COMMENT '公章类型（字典 rule_seal_type）',
    expected_unit VARCHAR(200)         DEFAULT NULL COMMENT '预期盖章单位名称',
    seal_order   INT          NOT NULL DEFAULT 1 COMMENT '盖章顺序',
    required     INT          NOT NULL DEFAULT 1 COMMENT '是否必需 0/1',
    consistency  INT          NOT NULL DEFAULT 1 COMMENT '是否校验单位一致性 0/1',
    sort_no      INT          NOT NULL DEFAULT 0,
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_rule_seal_item (rule_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '规则应盖公章清单';

CREATE TABLE IF NOT EXISTS biz_rule_ocr_item (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    rule_id     BIGINT       NOT NULL,
    page_no     VARCHAR(40)           DEFAULT NULL COMMENT '页码',
    item_name   VARCHAR(120) NOT NULL COMMENT '检测项',
    expect_text TEXT                  DEFAULT NULL COMMENT '识别文字 / 关键词',
    min_count   INT          NOT NULL DEFAULT 1 COMMENT '最少命中次数',
    tip         VARCHAR(300)          DEFAULT NULL COMMENT '提示说明',
    sort_no     INT          NOT NULL DEFAULT 0,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_rule_ocr_item (rule_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '规则 OCR 检测项';

CREATE TABLE IF NOT EXISTS biz_rule_version (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    rule_id      BIGINT       NOT NULL,
    rule_code    VARCHAR(40)  NOT NULL,
    version_no   VARCHAR(20)  NOT NULL,
    change_note  VARCHAR(500)          DEFAULT NULL,
    snapshot_json LONGTEXT             DEFAULT NULL COMMENT '规则快照',
    operator     VARCHAR(64)           DEFAULT NULL,
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_rule_version (rule_id),
    KEY idx_rule_version_code (rule_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '规则版本留痕';

CREATE TABLE IF NOT EXISTS biz_rule_case (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    rule_id        BIGINT       NOT NULL,
    rule_code      VARCHAR(40)  NOT NULL,
    case_no        VARCHAR(40)  NOT NULL COMMENT '用例编号',
    case_type      VARCHAR(20)  NOT NULL DEFAULT 'POSITIVE' COMMENT 'POSITIVE/NEGATIVE/BOUNDARY/INSUFFICIENT',
    title          VARCHAR(200) NOT NULL,
    input_json     TEXT                  DEFAULT NULL COMMENT '指标样例 JSON',
    expected_conclusion VARCHAR(20)      DEFAULT NULL COMMENT '期望结论 PASS/FAIL/INSUFFICIENT',
    expected_basis VARCHAR(500)          DEFAULT NULL,
    last_conclusion VARCHAR(20)          DEFAULT NULL,
    last_pass      INT                   DEFAULT NULL,
    last_run_time  DATETIME              DEFAULT NULL,
    sort_no        INT          NOT NULL DEFAULT 0,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_rule_case (rule_id, case_no),
    KEY idx_rule_case_rule (rule_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '规则用例集';

CREATE TABLE IF NOT EXISTS biz_rule_strategy (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    name           VARCHAR(200) NOT NULL COMMENT '策略名称',
    analysis_types VARCHAR(60)  NOT NULL DEFAULT 'CONSISTENCY' COMMENT '分析类型，逗号分隔',
    fund_field     VARCHAR(40)           DEFAULT NULL COMMENT '资金投向领域，空为全部',
    project_types  VARCHAR(100)          DEFAULT NULL COMMENT '适用项目类型，逗号分隔，空为全部',
    status         VARCHAR(20)  NOT NULL DEFAULT 'EFFECTIVE' COMMENT 'EFFECTIVE/DISABLED',
    remark         VARCHAR(500)          DEFAULT NULL,
    created_by     VARCHAR(64)           DEFAULT NULL,
    updated_by     VARCHAR(64)           DEFAULT NULL,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_rule_strategy_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '评审策略';

CREATE TABLE IF NOT EXISTS biz_rule_strategy_rel (
    id          BIGINT   NOT NULL AUTO_INCREMENT,
    strategy_id BIGINT   NOT NULL,
    rule_id     BIGINT   NOT NULL,
    rule_code   VARCHAR(40) NOT NULL,
    sort_no     INT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_strategy_rule (strategy_id, rule_id),
    KEY idx_strategy_rel (strategy_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '评审策略与规则关联';

CREATE TABLE IF NOT EXISTS biz_project_rule_exclude (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    project_id     BIGINT                DEFAULT NULL,
    project_code   VARCHAR(40)           DEFAULT NULL,
    project_name   VARCHAR(200)          DEFAULT NULL,
    rule_id        BIGINT       NOT NULL,
    rule_code      VARCHAR(40)  NOT NULL,
    rule_name      VARCHAR(200)          DEFAULT NULL,
    reason         VARCHAR(300) NOT NULL COMMENT '取消原因',
    operator       VARCHAR(64)           DEFAULT NULL,
    restored       INT          NOT NULL DEFAULT 0 COMMENT '是否已恢复 0/1',
    restore_by     VARCHAR(64)           DEFAULT NULL,
    restore_time   DATETIME              DEFAULT NULL,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_rule_exclude_project (project_id),
    KEY idx_rule_exclude_rule (rule_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '单项目临时取消规则留痕';

CREATE TABLE IF NOT EXISTS biz_rule_conclusion_elem (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    scope         VARCHAR(20)  NOT NULL DEFAULT 'ITEM' COMMENT 'ITEM 审核项 / PROJECT 项目',
    code          VARCHAR(40)  NOT NULL,
    name          VARCHAR(120) NOT NULL,
    elem_type     VARCHAR(20)  NOT NULL DEFAULT 'TEXT' COMMENT 'ENUM/TEXT/SWITCH',
    required      INT          NOT NULL DEFAULT 0,
    description   VARCHAR(500)          DEFAULT NULL,
    prompt        TEXT                  DEFAULT NULL COMMENT 'AI 生成提示词',
    text_template VARCHAR(500)          DEFAULT NULL COMMENT '文本模板',
    show_flag     INT          NOT NULL DEFAULT 0 COMMENT '是否参与展示 0/1',
    sort_no       INT          NOT NULL DEFAULT 0,
    status        VARCHAR(20)  NOT NULL DEFAULT 'EFFECTIVE' COMMENT 'EFFECTIVE/DISABLED',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_conclusion_elem (scope, code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '结论要素配置';

CREATE TABLE IF NOT EXISTS biz_rule_conclusion_item (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    elem_id     BIGINT       NOT NULL,
    elem_code   VARCHAR(40)  NOT NULL,
    code        VARCHAR(40)  NOT NULL,
    name        VARCHAR(120) NOT NULL,
    color       VARCHAR(20)           DEFAULT NULL COMMENT '字典 rule_conclusion_color',
    basis       VARCHAR(500)          DEFAULT NULL COMMENT '判定说明',
    is_backup   INT          NOT NULL DEFAULT 0 COMMENT '是否兜底项 0/1',
    sort_no     INT          NOT NULL DEFAULT 0,
    status      VARCHAR(20)  NOT NULL DEFAULT 'EFFECTIVE' COMMENT 'EFFECTIVE/DISABLED',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_conclusion_item (elem_id, code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '结论要素内容';

CREATE TABLE IF NOT EXISTS biz_rule_project_rule (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    conds_json     VARCHAR(500) NOT NULL COMMENT '判定条件 JSON 数组',
    join_type      VARCHAR(10)  NOT NULL DEFAULT 'AND' COMMENT 'AND/OR',
    conclusion     VARCHAR(40)  NOT NULL COMMENT '结论取值（audit_conclusion）',
    is_backup      INT          NOT NULL DEFAULT 0 COMMENT '是否兜底 0/1',
    enabled        INT          NOT NULL DEFAULT 1,
    sort_no        INT          NOT NULL DEFAULT 0,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '项目结论判定规则';

CREATE TABLE IF NOT EXISTS biz_rule_risk_rule (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    op          VARCHAR(10)  NOT NULL DEFAULT '>=',
    threshold   INT          NOT NULL DEFAULT 1 COMMENT '关键规则不通过数阈值',
    risk_level  VARCHAR(20)  NOT NULL COMMENT 'review_risk_level',
    enabled     INT          NOT NULL DEFAULT 1,
    sort_no     INT          NOT NULL DEFAULT 0,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '风险等级判定规则';

-- ============================================================
-- 枚举字典（页面下拉与标签统一从字典接口获取）
-- ============================================================
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('rule_type', '规则类型', 1),
('rule_status', '规则状态', 1),
('rule_analysis_type', '规则分析类型', 1),
('rule_case_type', '规则用例类型', 1),
('rule_seal_type', '公章类型', 1),
('rule_seal_doc', '印章识别文档', 1),
('rule_conclusion_elem', '结论要素类型', 1),
('rule_conclusion_color', '结论颜色', 1),
('rule_condition_op', '判定条件运算符', 1),
('rule_condition_join', '判定条件连接符', 1),
('rule_var_doc', '规则变量文档', 1);

INSERT IGNORE INTO sys_dict_item (type_code, code, name, sort, status, remark) VALUES
('rule_type', 'CODE', '代码逻辑', 1, 1, '表达式沙箱判定'),
('rule_type', 'AI', 'AI 智能体', 2, 1, '提示词驱动判定'),
('rule_type', 'SEAL', '印章识别', 3, 1, '印章检测判定'),
('rule_status', 'DRAFT', '草稿', 1, 1, NULL),
('rule_status', 'EFFECTIVE', '生效', 2, 1, NULL),
('rule_status', 'DISABLED', '停用', 3, 1, NULL),
('rule_status', 'ARCHIVED', '归档', 4, 1, NULL),
('rule_analysis_type', 'CONSISTENCY', '一致性', 1, 1, NULL),
('rule_analysis_type', 'COMPLIANCE', '合规性', 2, 1, NULL),
('rule_analysis_type', 'RATIONALITY', '合理性', 3, 1, NULL),
('rule_case_type', 'POSITIVE', '正向', 1, 1, NULL),
('rule_case_type', 'NEGATIVE', '反向', 2, 1, NULL),
('rule_case_type', 'BOUNDARY', '边界', 3, 1, NULL),
('rule_case_type', 'INSUFFICIENT', '依据不足', 4, 1, NULL),
('rule_seal_type', 'BAR_UNIT', '单位公章', 1, 1, NULL),
('rule_seal_type', 'BAR_DEPT', '主管部门公章', 2, 1, NULL),
('rule_seal_type', 'BAR_REVIEW', '评审机构章', 3, 1, NULL),
('rule_seal_doc', 'IMPL', '项目实施方案', 1, 1, NULL),
('rule_seal_doc', 'FIN', '财评报告', 2, 1, NULL),
('rule_seal_doc', 'LAW', '法律意见书', 3, 1, NULL),
('rule_seal_doc', 'SUPP', '发行情况补充说明', 4, 1, NULL),
('rule_conclusion_elem', 'ENUM', '枚举', 1, 1, NULL),
('rule_conclusion_elem', 'TEXT', '文本', 2, 1, NULL),
('rule_conclusion_elem', 'SWITCH', '开关', 3, 1, NULL),
('rule_conclusion_color', 'RED', '红（不通过/高风险）', 1, 1, 'red'),
('rule_conclusion_color', 'AMBER', '琥珀（待补充/中风险）', 2, 1, 'amber'),
('rule_conclusion_color', 'GREEN', '绿（通过/低风险）', 3, 1, 'green'),
('rule_conclusion_color', 'BLUE', '蓝（信息）', 4, 1, 'blue'),
('rule_conclusion_color', 'GRAY', '灰（停用/中性）', 5, 1, 'gray'),
('rule_condition_op', 'EQ', '=', 1, 1, '='),
('rule_condition_op', 'NE', '≠', 2, 1, '!='),
('rule_condition_op', 'GT', '>', 3, 1, '>'),
('rule_condition_op', 'GE', '≥', 4, 1, '>='),
('rule_condition_op', 'LT', '<', 5, 1, '<'),
('rule_condition_op', 'LE', '≤', 6, 1, '<='),
('rule_condition_join', 'AND', 'AND 且', 1, 1, NULL),
('rule_condition_join', 'OR', 'OR 或', 2, 1, NULL),
('rule_var_doc', 'SFA', '实施方案', 1, 1, NULL),
('rule_var_doc', 'CPB', '财评报告', 2, 1, NULL),
('rule_var_doc', 'LGL', '法律意见书', 3, 1, NULL),
('rule_var_doc', 'UNIT', '系统填报数据', 4, 1, NULL);

-- ============================================================
-- 菜单与按钮权限
-- ============================================================
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(19, 0, '规则库管理', 'M', '/rule-root', NULL, NULL, 'SetUp', 29, 1, 1),
(191, 19, '评审规则定义', 'C', '/rule/def', 'rule/index', 'rule:list', NULL, 1, 1, 1),
(192, 19, '评审策略管理', 'C', '/rule/strategy', 'rule/strategy', 'rule:strategy', NULL, 2, 1, 1),
(193, 19, '评审结论管理', 'C', '/rule/conclusion', 'rule/conclusion', 'rule:conclusion', NULL, 3, 1, 1),
(19101, 191, '新增规则', 'B', NULL, NULL, 'rule:create', NULL, 1, 0, 1),
(19102, 191, '修改规则', 'B', NULL, NULL, 'rule:update', NULL, 2, 0, 1),
(19103, 191, '删除规则', 'B', NULL, NULL, 'rule:delete', NULL, 3, 0, 1),
(19104, 191, '启用停用规则', 'B', NULL, NULL, 'rule:status', NULL, 4, 0, 1),
(19105, 191, '规则测试', 'B', NULL, NULL, 'rule:test', NULL, 5, 0, 1),
(19106, 191, '规则用例维护', 'B', NULL, NULL, 'rule:case', NULL, 6, 0, 1),
(19107, 191, '查看规则修改记录', 'B', NULL, NULL, 'rule:history', NULL, 7, 0, 1),
(19201, 192, '新增策略', 'B', NULL, NULL, 'rule:strategy:create', NULL, 1, 0, 1),
(19202, 192, '修改策略', 'B', NULL, NULL, 'rule:strategy:update', NULL, 2, 0, 1),
(19203, 192, '启用停用策略', 'B', NULL, NULL, 'rule:strategy:status', NULL, 3, 0, 1),
(19204, 192, '删除策略', 'B', NULL, NULL, 'rule:strategy:delete', NULL, 4, 0, 1),
(19205, 192, '项目临时取消规则', 'B', NULL, NULL, 'rule:exclude', NULL, 5, 0, 1),
(19301, 193, '保存结论配置', 'B', NULL, NULL, 'rule:conclusion:save', NULL, 1, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 19), (1, 191), (1, 192), (1, 193),
(1, 19101), (1, 19102), (1, 19103), (1, 19104), (1, 19105), (1, 19106), (1, 19107),
(1, 19201), (1, 19202), (1, 19203), (1, 19204), (1, 19205), (1, 19301),
(4, 19), (4, 191), (4, 192), (4, 193),
(4, 19101), (4, 19102), (4, 19103), (4, 19104), (4, 19105), (4, 19106), (4, 19107),
(4, 19201), (4, 19202), (4, 19203), (4, 19204), (4, 19205), (4, 19301);

-- ============================================================
-- 演示规则（原型规则库清单）
-- ============================================================
INSERT IGNORE INTO biz_rule
(id, code, name, analysis_type, rule_type, l1, l2, content, description, project_type, fund_field,
 batch_ver, version_no, owner, is_key, status, expression, expr_tested, expr_test_time, expr_test_result,
 ai_retry, ai_min_confidence, created_by, updated_by)
VALUES
(1, 'R-2026-061', '一案两书关键要素跨文本一致性', 'CONSISTENCY', 'AI', '文本间一致性',
 '“一案两书”中项目名称、总投资、总发债金额、债券期限、本息覆盖倍数、项目建设期限文本之间是否一致',
 '“一案两书”文本若有，必须保持一致。',
 NULL, NULL, NULL, '2026-B3', 'V1.2', '张审核', 0, 'EFFECTIVE', NULL, 0, NULL, NULL, 1, 0.7000, '李晨霞', '张审核'),
(2, 'R-2026-062', '一案两书关键要素同文一致性', 'CONSISTENCY', 'AI', '文本内一致性',
 '“一案两书”中关键信息项目名称、总投资、总发债金额、债券期限、本息覆盖倍数、项目建设期同一文本中前后是否一致',
 '检查每个文本内的一致性，同一文本前后必须保持一致。',
 NULL, NULL, NULL, '2026-B3', 'V1.0', '王工', 0, 'EFFECTIVE', NULL, 0, NULL, NULL, 1, 0.7000, '王工', '李晨霞'),
(3, 'R-2026-021', '实施方案盖章规范性核验', 'COMPLIANCE', 'SEAL', '材料合规性',
 '《实施方案》是否加盖项目单位、主管部门、财政部门公章；及财评报告、法律意见书盖章规范性',
 '《实施方案》须三方公章齐全，章面清晰、位置正确。',
 NULL, NULL, NULL, '2026-B3', 'V2.1', '张审核', 1, 'EFFECTIVE', NULL, 0, NULL, NULL, 1, 0.7000, '李晨霞', '张审核'),
(4, 'R-2026-063', '项目名称一致性校验', 'CONSISTENCY', 'CODE', '项目一致性',
 '《发行补充说明》中项目名称与《系统填报数据》是否一致',
 '补充说明与系统填报的项目名称须完全一致。',
 NULL, NULL, NULL, '2026-B3', 'V1.0', '李晨霞', 0, 'EFFECTIVE',
 'EQ(IMPL-A01@SFA, UNIT-D01@UNIT)', 1, NOW(), '表达式测试通过：正向样例判定通过', 1, 0.7000, '李晨霞', '李晨霞'),
(5, 'R-2026-064', '本年度发行金额一致性校验', 'CONSISTENCY', 'CODE', '项目一致性',
 '《发行补充说明》中的本年度发行金额与《系统填报数据》是否一致',
 '本年度发行金额以系统填报为准，补充说明须一致。',
 NULL, NULL, NULL, '2026-B3', 'V1.0', '王工', 0, 'EFFECTIVE',
 'EQ(IMPL-A06@SFA, UNIT-D04@UNIT)', 1, NOW(), '表达式测试通过：正向样例判定通过', 1, 0.7000, '王工', '王工'),
(6, 'R-2026-012', '项目总投资一致性校验', 'CONSISTENCY', 'CODE', '项目一致性',
 '《发行补充说明》中的项目总投资与《系统填报数据》是否一致',
 '三份材料取值一致视为通过，金额写法差异按数值比较。',
 NULL, NULL, NULL, '2026-B3', 'V2.1', '李晨霞', 0, 'EFFECTIVE',
 'SIMILAR(IMPL-A04@SFA, IMPL-A04@CPB, 0) AND SIMILAR(IMPL-A04@CPB, IMPL-A04@LGL, 0)',
 1, NOW(), '表达式测试通过：正向样例判定通过', 1, 0.7000, '李晨霞', '王工'),
(7, 'R-2026-065', '专项债券申请总金额一致性校验', 'CONSISTENCY', 'CODE', '项目一致性',
 '《发行补充说明》中的总发债金额与《系统填报数据》是否一致',
 '总发债金额须与系统填报值一致。',
 NULL, NULL, NULL, '2026-B3', 'V1.0', '张审核', 0, 'EFFECTIVE',
 'EQ(IMPL-A05@SFA, UNIT-D03@UNIT)', 1, NOW(), '表达式测试通过：正向样例判定通过', 1, 0.7000, '张审核', '张审核'),
(8, 'R-2026-018', '本息覆盖倍数合规校验', 'COMPLIANCE', 'CODE', '项目收益平衡',
 '《财务评价报告》测算的本息覆盖倍数是否达到监管参考线 1.2',
 '覆盖倍数低于 1.2 判不通过，未取到判依据不足。',
 NULL, NULL, NULL, '2026-B3', 'V1.4', '王工', 0, 'EFFECTIVE',
 'FIN-B10@CPB >= 1.2', 1, NOW(), '表达式测试通过：正向样例判定通过', 1, 0.7000, '王工', '李晨霞'),
(9, 'R-2026-066', '项目建设期说明核验', 'CONSISTENCY', 'CODE', '项目一致性',
 '《发行补充说明》中是否有项目建设期说明',
 '建设期已完工项目须在补充说明中体现延期说明。',
 NULL, NULL, NULL, '2026-B3', 'V0.9', '张审核', 0, 'DISABLED',
 'CONTAINS(IMPL-A08@SFA, "建设期")', 1, NOW(), '表达式测试通过：正向样例判定通过', 1, 0.7000, '张审核', '张审核'),
(10, 'R-2026-067', '本次发行金额一致性校验', 'CONSISTENCY', 'CODE', '项目一致性',
 '《发行补充说明》中的本次发行金额与《系统填报数据》是否一致',
 '本次发行金额与系统填报值比对，超容差判不通过。',
 NULL, NULL, NULL, '2026-B3', 'V0.9', '李晨霞', 0, 'DRAFT',
 'EQ(IMPL-A06@SFA, UNIT-D04@UNIT)', 0, NULL, NULL, 1, 0.7000, '李晨霞', '李晨霞'),
(11, 'R-2026-068', '已完成项目总投资一致性校验', 'CONSISTENCY', 'CODE', '项目一致性',
 '《发行补充说明》中的已完成项目总投资与《系统填报数据》是否一致',
 '已完成项目总投资以系统填报为准。',
 NULL, NULL, NULL, '2026-B3', 'V1.0', '王工', 0, 'EFFECTIVE',
 'EQ(IMPL-A04@UNIT, UNIT-D02@UNIT)', 1, NOW(), '表达式测试通过：正向样例判定通过', 1, 0.7000, '王工', '王工'),
(12, 'R-2026-069', '已发行专项债券金额一致性校验', 'CONSISTENCY', 'CODE', '项目一致性',
 '《发行补充说明》中的已发行专项债券金额与《系统填报数据》是否一致',
 '已发行金额须与系统累计发行金额一致。',
 NULL, NULL, NULL, '2026-B3', 'V1.0', '张审核', 0, 'EFFECTIVE',
 'EQ(IMPL-A05@SFA, UNIT-D03@UNIT)', 1, NOW(), '表达式测试通过：正向样例判定通过', 1, 0.7000, '张审核', '张审核'),
(13, 'R-2026-070', '发行补充说明盖章规范性核验', 'COMPLIANCE', 'SEAL', '材料合规性',
 '《发行补充说明》是否加盖项目单位、主管部门、财政部门公章',
 '补充说明须加盖三方公章并与实施方案一致。',
 NULL, NULL, NULL, '2026-B3', 'V1.0', '李晨霞', 0, 'EFFECTIVE', NULL, 0, NULL, NULL, 1, 0.7000, '李晨霞', '李晨霞'),
(14, 'R-2025-033', '实施方案签署日期合规校验', 'COMPLIANCE', 'SEAL', '材料合规性',
 '《实施方案》签署日期是否合规',
 '签署日期早于 2024 年判不合规。',
 NULL, NULL, NULL, '2025-B4', 'V1.0', '王工', 0, 'ARCHIVED', NULL, 0, NULL, NULL, 1, 0.7000, '王工', '王工'),
(15, 'R-2026-025', '方案错敏词识别', 'COMPLIANCE', 'AI', '项目敏感性',
 '《实施方案》中是否存在错敏词汇',
 '命中错敏词须标注位置并给出替换建议。',
 NULL, NULL, NULL, '2026-B3', 'V1.0', '张审核', 1, 'EFFECTIVE', NULL, 0, NULL, NULL, 2, 0.8000, '张审核', '李晨霞');

-- AI 规则提示词
UPDATE biz_rule SET
  ai_system_prompt = CONCAT('你是政府专项债券项目申报材料审核专家，负责“', l1, '”类审核。仅依据给定材料原文判断，不得臆测或补写；结论须给出原文摘录与页码。'),
  ai_user_prompt = CONCAT('审核对象：《实施方案》《财务评价报告》《法律意见书》《系统填报数据》\n审核要点：', COALESCE(l2, name),
    '\n输出格式：JSON {"conclusion":"PASS/FAIL/INSUFFICIENT","basis":"原文摘录 + 页码","differences":["差异项"]}')
WHERE rule_type = 'AI';

-- 印章规则配置
UPDATE biz_rule SET seal_doc_scope = '《实施方案》《财评报告》《法律意见书》落款页',
  seal_min_confidence = 0.8500, seal_tilt_max = 15, seal_cover_max = 20,
  seal_ocr = 1, seal_pos = 1, seal_abn = 1, seal_order = 1
WHERE id = 3;
UPDATE biz_rule SET seal_doc_scope = '《发行补充说明》落款页',
  seal_min_confidence = 0.8500, seal_tilt_max = 15, seal_cover_max = 20,
  seal_ocr = 1, seal_pos = 1, seal_abn = 1, seal_order = 1
WHERE id = 13;
UPDATE biz_rule SET seal_doc_scope = '《实施方案》落款页',
  seal_min_confidence = 0.8000, seal_tilt_max = 20, seal_cover_max = 25,
  seal_ocr = 1, seal_pos = 0, seal_abn = 1, seal_order = 0
WHERE id = 14;

INSERT IGNORE INTO biz_rule_seal_item
(id, rule_id, doc_name, page_region, seal_type, expected_unit, seal_order, required, consistency, sort_no)
VALUES
(1, 3, 'IMPL', '落款页', 'BAR_UNIT', '项目单位', 1, 1, 1, 1),
(2, 3, 'IMPL', '落款页', 'BAR_DEPT', '主管部门', 2, 1, 1, 2),
(3, 3, 'IMPL', '落款页', 'BAR_UNIT', '财政部门', 3, 1, 1, 3),
(4, 3, 'FIN', '落款页', 'BAR_REVIEW', '评审机构', 1, 0, 1, 4),
(5, 13, 'SUPP', '落款页', 'BAR_UNIT', '项目单位', 1, 1, 1, 1),
(6, 13, 'SUPP', '落款页', 'BAR_DEPT', '主管部门', 2, 1, 1, 2),
(7, 13, 'SUPP', '落款页', 'BAR_UNIT', '财政部门', 3, 1, 1, 3),
(8, 14, 'IMPL', '落款页', 'BAR_UNIT', '项目单位', 1, 1, 0, 1);

INSERT IGNORE INTO biz_rule_ocr_item (id, rule_id, page_no, item_name, expect_text, min_count, tip, sort_no) VALUES
(1, 3, 'P1', '项目名称', '城东产业园区基础设施建设项目', 1, '封面项目名称须与申报名称完全一致（含括号全半角）', 1),
(2, 3, 'P3', '项目总投资', '45,300.00', 1, '投资估算表合计值须为 45,300.00 万元', 2),
(3, 3, 'P5', '专项债券资金', '28,500.00', 1, '债券资金规模须与项目信息表申请金额一致', 3),
(4, 3, '落款页', '三方公章', '项目单位 / 主管部门 / 财政部门', 3, '按项目单位→主管部门→财政部门顺序加盖', 4),
(5, 3, '落款页', '签署日期', '2026 年 11 月', 1, '落款日期不得早于实施方案编制基准日', 5);

-- ============================================================
-- 规则版本留痕（初始版本）
-- ============================================================
INSERT IGNORE INTO biz_rule_version (id, rule_id, rule_code, version_no, change_note, snapshot_json, operator, create_time)
SELECT r.id, r.id, r.code, r.version_no,
       CONCAT('新建规则，初始化 ', r.rule_type, ' 规则配置'),
       JSON_OBJECT('name', r.name, 'analysisType', r.analysis_type, 'ruleType', r.rule_type,
                   'l1', r.l1, 'l2', r.l2, 'content', r.content, 'expression', r.expression,
                   'status', r.status, 'versionNo', r.version_no),
       COALESCE(r.created_by, '系统'), r.create_time
FROM biz_rule r
WHERE NOT EXISTS (SELECT 1 FROM biz_rule_version v WHERE v.rule_id = r.id);

-- ============================================================
-- 规则用例集（正向 / 反向 / 边界 / 依据不足）
-- ============================================================
INSERT IGNORE INTO biz_rule_case
(id, rule_id, rule_code, case_no, case_type, title, input_json, expected_conclusion, expected_basis, sort_no)
VALUES
(1, 6, 'R-2026-012', 'CASE-012-01', 'POSITIVE', '三份材料项目总投资完全一致',
 '{"IMPL-A04@SFA":"45300.00","IMPL-A04@CPB":"45300.00","IMPL-A04@LGL":"45300.00"}', 'PASS', '三份材料取值一致，判定通过', 1),
(2, 6, 'R-2026-012', 'CASE-012-02', 'NEGATIVE', '财评报告与实施方案差 1 万元',
 '{"IMPL-A04@SFA":"45300.00","IMPL-A04@CPB":"45301.00","IMPL-A04@LGL":"45301.00"}', 'FAIL', '存在实质性差异，判定不通过', 2),
(3, 6, 'R-2026-012', 'CASE-012-03', 'BOUNDARY', '取值写法不同但金额相同（45300 与 45,300.00）',
 '{"IMPL-A04@SFA":"45,300.00","IMPL-A04@CPB":"45300","IMPL-A04@LGL":"45300.0"}', 'PASS', '数值相等视为一致，判定通过', 3),
(4, 6, 'R-2026-012', 'CASE-012-04', 'INSUFFICIENT', '法律意见书未取到项目总投资',
 '{"IMPL-A04@SFA":"45300.00","IMPL-A04@CPB":"45300.00"}', 'INSUFFICIENT', '缺少法律意见书指标值，判定依据不足', 4),
(5, 8, 'R-2026-018', 'CASE-018-01', 'POSITIVE', '本息覆盖倍数 1.26 高于参考线',
 '{"FIN-B10@CPB":"1.26"}', 'PASS', '达到监管参考线，判定通过', 1),
(6, 8, 'R-2026-018', 'CASE-018-02', 'NEGATIVE', '本息覆盖倍数 1.10 低于参考线',
 '{"FIN-B10@CPB":"1.10"}', 'FAIL', '低于 1.2 参考线，判定不通过', 2),
(7, 8, 'R-2026-018', 'CASE-018-03', 'BOUNDARY', '本息覆盖倍数正好 1.2',
 '{"FIN-B10@CPB":"1.2"}', 'PASS', '等于参考线视为达标', 3),
(8, 8, 'R-2026-018', 'CASE-018-04', 'INSUFFICIENT', '财评报告未取到本息覆盖倍数',
 '{}', 'INSUFFICIENT', '缺少本息覆盖倍数，判定依据不足', 4);

-- ============================================================
-- 评审策略与关联规则
-- ============================================================
INSERT IGNORE INTO biz_rule_strategy
(id, name, analysis_types, fund_field, project_types, status, remark, created_by, updated_by)
VALUES
(1, '跨文档关键数值一致性', 'CONSISTENCY', 'MUNICIPAL', NULL, 'EFFECTIVE', '市政和产业园区基础设施领域的跨文档数值比对', '李晨霞', '李晨霞'),
(2, '实施方案用印规范性核验', 'COMPLIANCE', 'TRAFFIC', NULL, 'EFFECTIVE', '交通基础设施领域的用印规范核验', '张审核', '张审核'),
(3, '文本间与文本内一致性校验', 'CONSISTENCY', 'MUNICIPAL', NULL, 'EFFECTIVE', '文本间与文本内两类一致性规则组合', '李晨霞', '王工'),
(4, '发行前固定要素一致性', 'CONSISTENCY', 'SOCIAL', 'NEW', 'EFFECTIVE', '新建项目发行前固定要素比对', '王工', '王工'),
(5, '方案敏感词与签署日期合规', 'COMPLIANCE', 'AGRICULTURE', NULL, 'DISABLED', '农林水利领域敏感词与签署日期核验', '张审核', '张审核'),
(6, '建设状态与开工日期逻辑', 'RATIONALITY', 'AGRICULTURE', NULL, 'DISABLED', '规则待补充，暂未关联规则', '王工', '王工');

INSERT IGNORE INTO biz_rule_strategy_rel (id, strategy_id, rule_id, rule_code, sort_no) VALUES
(1, 1, 6, 'R-2026-012', 1),
(2, 1, 8, 'R-2026-018', 2),
(3, 1, 7, 'R-2026-065', 3),
(4, 1, 5, 'R-2026-064', 4),
(5, 2, 3, 'R-2026-021', 1),
(6, 3, 1, 'R-2026-061', 1),
(7, 3, 2, 'R-2026-062', 2),
(8, 4, 4, 'R-2026-063', 1),
(9, 4, 5, 'R-2026-064', 2),
(10, 4, 6, 'R-2026-012', 3),
(11, 4, 7, 'R-2026-065', 4),
(12, 4, 8, 'R-2026-018', 5),
(13, 5, 15, 'R-2026-025', 1),
(14, 5, 14, 'R-2025-033', 2);

-- ============================================================
-- 结论体系：审核项结论要素与内容
-- ============================================================
INSERT IGNORE INTO biz_rule_conclusion_elem
(id, scope, code, name, elem_type, required, description, prompt, text_template, show_flag, sort_no, status)
VALUES
(1, 'ITEM', 'RESULT', '结论状态', 'ENUM', 1, '审核项结论的取值，固定三档，决定项目结论汇总与报告展示', NULL, NULL, 1, 1, 'EFFECTIVE'),
(2, 'ITEM', 'BASIS', '判定依据', 'TEXT', 0, '结论必须可回溯：引用规则级结论、政策条款与材料原文，随报告一并存档',
 '你是专项债券项目审核结论的汇编助手。请依据规则执行结果列出判定依据：引用的规则级结论（规则编号 + 结论）、支撑的政策条款原文（文件名 + 条款号）、材料原文引用（材料名称 + 页码 + 原文片段）、指标数据及计算口径。不得引用未在材料中出现的条款或数据；依据不足时明确说明缺哪类材料。', NULL, 1, 2, 'EFFECTIVE'),
(3, 'ITEM', 'LOC', '问题定位', 'TEXT', 0, '问题落在哪份材料、哪一页哪一条，供复核人员直接跳转核对',
 '你是专项债券项目审核结论的定位助手。请把每个问题定位到最小可核对单元：材料名称与文档类型、页码/章节/条款位置、涉及的指标字段与取值、原文片段起止位置；表格给出表格名称与行号。定位粒度以复核人员可直接翻页核对为准。', NULL, 1, 3, 'EFFECTIVE'),
(4, 'ITEM', 'HINT', '规则提示信息', 'TEXT', 0, '命中规则时逐条输出的提示语，含规则编号、名称与结论',
 '你是专项债券项目审核提示语生成助手。请按「规则编号 + 规则名称 + 规则结论 + 具体提示」的句式，为每条命中规则生成一条提示语，不超过 60 字，规则结论为「依据不足」时须写明缺哪类材料。',
 '{{rule_code}} {{rule_name}}：{{rule_conclusion}}。{{rule_tip}}', 1, 4, 'EFFECTIVE'),
(5, 'ITEM', 'SUMMARY', 'AI 分析摘要', 'TEXT', 0, '模型对疑点的归并说明与研判理由，含置信度，供人工复核参考',
 '你是专项债券项目审核分析助手。请汇总本批次规则执行结果：命中疑点总数、集中在哪类审核条目、主要问题、模型置信度。用一段话概述，不超过 120 字，并声明「以上为规则执行结果的汇总说明，不替代人工判断」。', NULL, 1, 5, 'EFFECTIVE'),
(6, 'ITEM', 'RVIN', '人工复核输入区', 'SWITCH', 0, '控制评审结论页是否展示人工复核意见输入区（复核意见、复核人、复核时间）', NULL, NULL, 1, 6, 'EFFECTIVE'),
(7, 'PROJECT', 'PRES', '项目结论取值', 'ENUM', 1, '项目结论由审核项结论汇总而来，取值固定，兜底一项', NULL, NULL, 1, 1, 'EFFECTIVE');

INSERT IGNORE INTO biz_rule_conclusion_item
(id, elem_id, elem_code, code, name, color, basis, is_backup, sort_no, status)
VALUES
(1, 1, 'RESULT', 'P-01', '建议通过', 'GREEN', '审核项各指标与材料一致，未发现差异项', 0, 1, 'EFFECTIVE'),
(2, 1, 'RESULT', 'P-02', '建议不通过', 'RED', '存在实质性差异或不符合政策口径，须退回更正', 0, 2, 'EFFECTIVE'),
(3, 1, 'RESULT', 'P-03', '依据不足', 'AMBER', '关键材料缺失或无法判定，须补正后复核', 0, 3, 'EFFECTIVE'),
(4, 7, 'PRES', 'PC-01', '建议不通过', 'RED', '任一关键审核项不通过，或不通过规则数、通过率触及判定条件', 0, 1, 'EFFECTIVE'),
(5, 7, 'PRES', 'PC-02', '依据不足', 'AMBER', '无「不通过」结论，且存在依据不足的审核项', 0, 2, 'EFFECTIVE'),
(6, 7, 'PRES', 'PC-03', '建议通过', 'GREEN', '兜底：未命中上述任一判定条件', 1, 99, 'EFFECTIVE');

INSERT IGNORE INTO biz_rule_project_rule (id, conds_json, join_type, conclusion, is_backup, enabled, sort_no) VALUES
(1, '[{"field":"fail_cnt","op":"GE","value":1}]', 'AND', 'PC-02', 0, 1, 1),
(2, '[{"field":"na_cnt","op":"GE","value":1}]', 'AND', 'PC-03', 0, 1, 2),
(3, '[]', 'AND', 'PC-01', 1, 1, 99);

INSERT IGNORE INTO biz_rule_risk_rule (id, op, threshold, risk_level, enabled, sort_no) VALUES
(1, 'GE', 3, 'HIGH', 1, 1),
(2, 'GE', 1, 'MID', 1, 2);
