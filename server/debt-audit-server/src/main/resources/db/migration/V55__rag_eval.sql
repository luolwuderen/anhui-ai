-- ============================================================
-- V55 三期 RAG 评测体系（T11-01）
-- 1. 问题集：检索问题 + 期望要点 + 标准出处文档
-- 2. 评测批次与明细：命中率 / 召回率 recall@k / 引用准确率
-- 3. 字典与菜单权限
-- 说明：脚本可重复执行；不预置问题集，避免伪造评测样本
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_rag_eval_case (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    lib_id            BIGINT                DEFAULT NULL COMMENT '限定知识库，为空表示全库检索',
    question          VARCHAR(500) NOT NULL COMMENT '评测问题',
    expected_keywords VARCHAR(500) NOT NULL COMMENT '期望要点，多个用 | 分隔',
    expected_doc_id   BIGINT                DEFAULT NULL COMMENT '标准出处文档ID，为空则不参与引用准确率',
    top_k             INT          NOT NULL DEFAULT 5 COMMENT '召回条数',
    status            VARCHAR(20)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED/DISABLED',
    remark            VARCHAR(300)          DEFAULT NULL,
    create_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_rag_case_lib (lib_id),
    KEY idx_rag_case_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT 'RAG 评测问题集';

CREATE TABLE IF NOT EXISTS biz_rag_eval_batch (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    batch_no            VARCHAR(40)  NOT NULL COMMENT '评测批次号',
    lib_id              BIGINT                DEFAULT NULL COMMENT '检索范围',
    top_k               INT          NOT NULL DEFAULT 5,
    case_total          INT          NOT NULL DEFAULT 0 COMMENT '参与题数',
    hit_count           INT          NOT NULL DEFAULT 0 COMMENT '命中题数',
    miss_count          INT          NOT NULL DEFAULT 0 COMMENT '未命中题数',
    hit_rate            DECIMAL(6, 4)         DEFAULT NULL COMMENT '命中率',
    recall_rate         DECIMAL(6, 4)         DEFAULT NULL COMMENT '要点召回率 recall@k',
    citation_accuracy   DECIMAL(6, 4)         DEFAULT NULL COMMENT '引用准确率，未配置出处时为 NULL',
    citation_case_count INT          NOT NULL DEFAULT 0 COMMENT '参与引用准确率的题数',
    retrieval_method    VARCHAR(20)           DEFAULT NULL COMMENT 'HYBRID/KEYWORD，取自检索结果',
    avg_latency_ms      INT          NOT NULL DEFAULT 0 COMMENT '单题平均耗时（毫秒）',
    operator            VARCHAR(64)           DEFAULT NULL,
    create_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finish_time         DATETIME              DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_rag_batch_no (batch_no),
    KEY idx_rag_batch_time (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT 'RAG 评测批次';

CREATE TABLE IF NOT EXISTS biz_rag_eval_detail (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    batch_id          BIGINT       NOT NULL,
    case_id           BIGINT                DEFAULT NULL COMMENT '问题集ID，删除问题集后保留快照',
    question          VARCHAR(500) NOT NULL COMMENT '问题快照',
    expected_keywords VARCHAR(500)          DEFAULT NULL COMMENT '要点快照',
    top_k             INT          NOT NULL DEFAULT 5,
    hit               TINYINT      NOT NULL DEFAULT 0 COMMENT '是否命中',
    hit_keywords      INT          NOT NULL DEFAULT 0 COMMENT 'top-k 覆盖要点数',
    keyword_total     INT          NOT NULL DEFAULT 0 COMMENT '要点总数',
    recall_rate       DECIMAL(6, 4)         DEFAULT NULL COMMENT '该题要点召回率',
    citation_ok       TINYINT               DEFAULT NULL COMMENT '是否命中标准出处；未配置出处为 NULL',
    cited_count       INT          NOT NULL DEFAULT 0 COMMENT '该题返回结果条数',
    expected_cited    INT          NOT NULL DEFAULT 0 COMMENT '来自标准出处且含要点的结果条数',
    top_doc_name      VARCHAR(200)          DEFAULT NULL COMMENT '首条结果文档',
    top_section       VARCHAR(120)          DEFAULT NULL COMMENT '首条结果章节',
    top_score         DECIMAL(6, 4)         DEFAULT NULL COMMENT '首条结果融合分',
    latency_ms        INT          NOT NULL DEFAULT 0,
    create_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_rag_detail_batch (batch_id),
    KEY idx_rag_detail_case (case_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT 'RAG 评测明细';

-- ============================================================
-- 字典
-- ============================================================
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('rag_eval_case_status', 'RAG 评测问题状态', 1);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'rag_eval_case_status', 'ENABLED', '启用', 1, 1, '参与评测' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'rag_eval_case_status' AND code = 'ENABLED');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'rag_eval_case_status', 'DISABLED', '停用', 2, 1, '不参与评测' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'rag_eval_case_status' AND code = 'DISABLED');

-- ============================================================
-- 菜单：AI 运营 / RAG 评测
-- ============================================================
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(93, 90, 'RAG 评测', 'C', '/ai/rag-eval', 'ai/ragEval', 'ai:rag:view', NULL, 3, 1, 1),
(9301, 93, '维护问题集', 'B', NULL, NULL, 'ai:rag:manage', NULL, 1, 0, 1),
(9302, 93, '执行评测', 'B', NULL, NULL, 'ai:rag:run', NULL, 2, 0, 1),
(9303, 93, '导出评测明细', 'B', NULL, NULL, 'ai:rag:export', NULL, 3, 0, 1);

-- 角色授权：三类管理员可查看；维护与执行限系统管理员、安全管理员
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 93), (1, 9301), (1, 9302), (1, 9303),
(2, 93), (2, 9301), (2, 9302), (2, 9303),
(3, 93);
