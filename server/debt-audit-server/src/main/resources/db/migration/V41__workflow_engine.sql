-- ============================================================
-- V41 工作流编排 DSL v2：流程定义、运行记录、字典、权限与演示流程
-- 说明：DDL 一次执行；数据写入均带 NOT EXISTS / INSERT IGNORE，可重复执行
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_workflow (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    name            VARCHAR(120) NOT NULL COMMENT '流程名称',
    description     VARCHAR(500)          DEFAULT NULL COMMENT '流程说明',
    status          VARCHAR(20)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT 草稿 / ENABLED 启用 / DISABLED 停用',
    version         VARCHAR(20)  NOT NULL DEFAULT 'V1.0' COMMENT '定义版本号',
    fail_strategy   VARCHAR(20)  NOT NULL DEFAULT 'ABORT' COMMENT '流程级失败策略',
    node_count      INT          NOT NULL DEFAULT 0 COMMENT '节点数',
    edge_count      INT          NOT NULL DEFAULT 0 COMMENT '连线数',
    definition_json MEDIUMTEXT            DEFAULT NULL COMMENT '编排 DSL v2 定义',
    created_by      VARCHAR(64)           DEFAULT NULL COMMENT '创建人',
    updated_by      VARCHAR(64)           DEFAULT NULL COMMENT '最近保存人',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_workflow_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '工作流定义';

CREATE TABLE IF NOT EXISTS biz_workflow_run (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    workflow_id      BIGINT       NOT NULL COMMENT '流程ID',
    workflow_name    VARCHAR(120)          DEFAULT NULL COMMENT '流程名称快照',
    workflow_version VARCHAR(20)           DEFAULT NULL COMMENT '流程版本快照',
    run_no           VARCHAR(64)  NOT NULL COMMENT '运行编号',
    trigger_type     VARCHAR(20)  NOT NULL DEFAULT 'MANUAL' COMMENT 'MANUAL 手动 / SYSTEM 任务',
    status           VARCHAR(20)  NOT NULL COMMENT 'SUCCESS / PARTIAL / FAILED',
    node_count       INT          NOT NULL DEFAULT 0 COMMENT '节点数',
    duration_ms      BIGINT                DEFAULT NULL COMMENT '耗时（毫秒）',
    input_json       MEDIUMTEXT            DEFAULT NULL COMMENT '运行入参',
    output_json      MEDIUMTEXT            DEFAULT NULL COMMENT '运行出参',
    trace_json       MEDIUMTEXT            DEFAULT NULL COMMENT '节点级追踪快照',
    error_message    VARCHAR(1000)         DEFAULT NULL COMMENT '失败原因',
    operator         VARCHAR(64)           DEFAULT NULL COMMENT '执行人',
    start_time       DATETIME              DEFAULT NULL COMMENT '开始时间',
    end_time         DATETIME              DEFAULT NULL COMMENT '结束时间',
    create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_workflow_run_no (run_no),
    KEY idx_workflow_run (workflow_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '工作流运行记录';

-- ============================================================
-- 字典：状态、失败策略、运行状态、触发方式、节点类型
-- ============================================================
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('workflow_status', '工作流状态', 1),
('workflow_fail_strategy', '工作流失败策略', 1),
('workflow_run_status', '工作流运行状态', 1),
('workflow_trigger_type', '工作流触发方式', 1),
('workflow_node_type', '工作流节点类型', 1);

INSERT IGNORE INTO sys_dict_item (type_code, code, name, sort, status, remark) VALUES
('workflow_status', 'DRAFT', '草稿', 1, 1, 'amber'),
('workflow_status', 'ENABLED', '已启用', 2, 1, 'green'),
('workflow_status', 'DISABLED', '已停用', 3, 1, 'gray'),
('workflow_fail_strategy', 'ABORT', '终止并标记依据不足', 1, 1, 'red'),
('workflow_fail_strategy', 'RETRY', '重试后终止', 2, 1, 'amber'),
('workflow_fail_strategy', 'SKIP', '跳过继续', 3, 1, 'blue'),
('workflow_fail_strategy', 'CONTINUE', '记录失败并继续', 4, 1, 'gray'),
('workflow_run_status', 'SUCCESS', '成功', 1, 1, 'green'),
('workflow_run_status', 'PARTIAL', '部分成功', 2, 1, 'amber'),
('workflow_run_status', 'FAILED', '失败', 3, 1, 'red'),
('workflow_trigger_type', 'MANUAL', '手动试运行', 1, 1, 'blue'),
('workflow_trigger_type', 'SYSTEM', '任务触发', 2, 1, 'gray'),
('workflow_node_type', 'input', '数据接入', 1, 1, '#1B7FB8'),
('workflow_node_type', 'fmt', '多格式兼容', 2, 1, '#7C3AED'),
('workflow_node_type', 'ocr', 'OCR 文字识别', 3, 1, '#0E7490'),
('workflow_node_type', 'parse', '文档解析', 4, 1, '#6A4BAD'),
('workflow_node_type', 'rag', '向量化入库', 5, 1, '#854F0B'),
('workflow_node_type', 'ragq', 'RAG 检索增强', 6, 1, '#B45309'),
('workflow_node_type', 'extract', '指标提取', 7, 1, '#0D6E5A'),
('workflow_node_type', 'ai', 'AI 推理', 8, 1, '#534AB7'),
('workflow_node_type', 'rule', '规则判断', 9, 1, '#A32D2D'),
('workflow_node_type', 'expert', '专家知识库', 10, 1, '#0D9488'),
('workflow_node_type', 'cond', '条件分支', 11, 1, '#B7791F'),
('workflow_node_type', 'fork', '并行分支', 12, 1, '#0E7490'),
('workflow_node_type', 'agg', '结果聚合', 13, 1, '#15508F'),
('workflow_node_type', 'output', '结果输出', 14, 1, '#334155'),
('workflow_node_type', 'subflow', '子流程', 15, 1, '#6B7280');

-- ============================================================
-- 菜单权限
-- ============================================================
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(1501, 15, '保存流程', 'B', NULL, NULL, 'workflow:save', NULL, 1, 0, 1),
(1502, 15, '启用停用流程', 'B', NULL, NULL, 'workflow:publish', NULL, 2, 0, 1),
(1503, 15, '试运行流程', 'B', NULL, NULL, 'workflow:run', NULL, 3, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 1501), (1, 1502), (1, 1503),
(4, 1501), (4, 1502), (4, 1503);

-- ============================================================
-- 演示流程：标准审核 / 条件分支 / 并行分支
-- ============================================================
INSERT INTO biz_workflow
(name, description, status, version, fail_strategy, node_count, edge_count, definition_json, created_by, updated_by)
SELECT '标准审核流程', '数据接入 → 多格式归一 → 解析入库 → 指标提取 → 规则/AI/专家三路研判 → 聚合输出',
       'ENABLED', 'V3.2', 'ABORT', 11, 12,
       '{"name":"标准审核流程","description":"数据接入 → 多格式归一 → 解析入库 → 指标提取 → 规则/AI/专家三路研判 → 聚合输出","failStrategy":"ABORT","nodes":[{"id":"n1","type":"input","name":"数据接入","config":{},"x":16,"y":110},{"id":"n2","type":"fmt","name":"多格式兼容","config":{},"x":196,"y":110},{"id":"n3","type":"ocr","name":"OCR 文字识别","config":{},"x":376,"y":110},{"id":"n4","type":"parse","name":"文档解析","config":{},"x":556,"y":110},{"id":"n5","type":"rag","name":"向量化入库","config":{},"x":736,"y":110},{"id":"n6","type":"extract","name":"指标提取","config":{},"x":906,"y":110},{"id":"n7","type":"rule","name":"规则判断","config":{},"x":1090,"y":16},{"id":"n8","type":"ai","name":"AI 推理","config":{},"x":1090,"y":130},{"id":"n9","type":"expert","name":"专家知识库","config":{},"x":1090,"y":244},{"id":"n10","type":"agg","name":"结果聚合","config":{},"x":1280,"y":130},{"id":"n11","type":"output","name":"结果输出","config":{},"x":1460,"y":130}],"edges":[{"from":"n1","to":"n2","label":"原始材料文件列表"},{"from":"n2","to":"n3","label":"标准化文档流"},{"from":"n3","to":"n4","label":"识别文本块"},{"from":"n4","to":"n5","label":"文本块"},{"from":"n5","to":"n6","label":"向量片段"},{"from":"n6","to":"n7","label":"结构化指标集"},{"from":"n6","to":"n8","label":"结构化指标集"},{"from":"n6","to":"n9","label":"结构化指标集"},{"from":"n7","to":"n10","label":"规则结论"},{"from":"n8","to":"n10","label":"AI 结论"},{"from":"n9","to":"n10","label":"案例参考"},{"from":"n10","to":"n11","label":"结论汇总"}]}',
       '系统管理员', '系统管理员'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_workflow WHERE name = '标准审核流程');

INSERT INTO biz_workflow
(name, description, status, version, fail_strategy, node_count, edge_count, definition_json, created_by, updated_by)
SELECT '专项债券发行材料智能审核流程', '指标齐备性条件分支：齐备进入规则与 AI 研判，缺失标记补正后聚合输出',
       'ENABLED', 'V2.0', 'SKIP', 10, 11,
       '{"name":"专项债券发行材料智能审核流程","description":"指标齐备性条件分支：齐备进入规则与 AI 研判，缺失标记补正后聚合输出","failStrategy":"SKIP","nodes":[{"id":"z1","type":"input","name":"数据接入","config":{},"x":16,"y":168},{"id":"z2","type":"fmt","name":"多格式兼容","config":{},"x":186,"y":168},{"id":"z3","type":"extract","name":"指标提取","config":{},"x":356,"y":168},{"id":"z4","type":"cond","name":"指标齐备性判断","config":{"mode":"exclusive"},"x":526,"y":168},{"id":"z5","type":"ragq","name":"RAG 检索增强","config":{},"x":710,"y":168},{"id":"z6","type":"rule","name":"规则判断","config":{},"x":890,"y":96},{"id":"z7","type":"ai","name":"AI 推理","config":{},"x":890,"y":240},{"id":"z8","type":"agg","name":"研判结果聚合","config":{},"x":1080,"y":168},{"id":"z9","type":"agg","name":"结果聚合","config":{},"x":1260,"y":168},{"id":"z10","type":"output","name":"结果输出","config":{},"x":1440,"y":168}],"edges":[{"from":"z1","to":"z2","label":"原始材料"},{"from":"z2","to":"z3","label":"标准化文档流"},{"from":"z3","to":"z4","label":"结构化指标集"},{"from":"z4","to":"z5","condition":"indicatorComplete == true","label":"齐备 → 检索依据"},{"from":"z4","to":"z9","condition":"","label":"缺失 → 标记补正"},{"from":"z5","to":"z6","label":"政策条文"},{"from":"z5","to":"z7","label":"政策条文"},{"from":"z6","to":"z8","label":"规则结论"},{"from":"z7","to":"z8","label":"AI 结论"},{"from":"z8","to":"z9","label":"研判汇总"},{"from":"z9","to":"z10","label":"结论输出"}]}',
       '系统管理员', '系统管理员'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_workflow WHERE name = '专项债券发行材料智能审核流程');

INSERT INTO biz_workflow
(name, description, status, version, fail_strategy, node_count, edge_count, definition_json, created_by, updated_by)
SELECT '复核抽查并行流程', '并行分支同时调度 AI 抽查、专家案例与规则复核，汇聚后输出抽查报告',
       'DRAFT', 'V0.9', 'RETRY', 7, 8,
       '{"name":"复核抽查并行流程","description":"并行分支同时调度 AI 抽查、专家案例与规则复核，汇聚后输出抽查报告","failStrategy":"RETRY","nodes":[{"id":"f1","type":"input","name":"数据接入","config":{},"x":16,"y":150},{"id":"f2","type":"fork","name":"并行抽查","config":{},"x":196,"y":150},{"id":"f3","type":"ai","name":"AI 抽查研判","config":{"maxRetries":2},"failStrategy":"RETRY","x":376,"y":24},{"id":"f4","type":"expert","name":"案例比对","config":{},"x":376,"y":150},{"id":"f5","type":"rule","name":"规则复核","config":{},"x":376,"y":276},{"id":"f6","type":"agg","name":"抽查结果聚合","config":{},"x":566,"y":150},{"id":"f7","type":"output","name":"结果输出","config":{},"x":746,"y":150}],"edges":[{"from":"f1","to":"f2","label":"项目清单"},{"from":"f2","to":"f3","label":"AI 分支"},{"from":"f2","to":"f4","label":"案例分支"},{"from":"f2","to":"f5","label":"规则分支"},{"from":"f3","to":"f6","label":"AI 结论"},{"from":"f4","to":"f6","label":"案例参考"},{"from":"f5","to":"f6","label":"规则结论"},{"from":"f6","to":"f7","label":"抽查汇总"}]}',
       '系统管理员', '系统管理员'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_workflow WHERE name = '复核抽查并行流程');
