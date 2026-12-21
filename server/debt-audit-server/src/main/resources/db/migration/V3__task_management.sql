-- ============================================================
-- V3 任务管理：项目主数据 + 审核任务 + 任务项目关联 + 按钮权限
-- ============================================================

CREATE TABLE biz_project (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    project_code VARCHAR(50)  NOT NULL COMMENT '项目编码',
    project_name VARCHAR(200) NOT NULL COMMENT '项目名称',
    region       VARCHAR(50)           DEFAULT NULL COMMENT '区划',
    batch        VARCHAR(80)           DEFAULT NULL COMMENT '申报批次',
    unit         VARCHAR(100)          DEFAULT NULL COMMENT '申报单位',
    project_type VARCHAR(50)           DEFAULT NULL COMMENT '项目类型',
    fund_field   VARCHAR(80)           DEFAULT NULL COMMENT '资金投向领域',
    maturity     INT          NOT NULL DEFAULT 0 COMMENT '资料成熟度（百分比）',
    status       TINYINT      NOT NULL DEFAULT 1 COMMENT '1 有效 0 失效',
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_project_code (project_code),
    KEY idx_project_region (region),
    KEY idx_project_batch (batch)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '专项债券项目';

CREATE TABLE biz_task (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    name           VARCHAR(200) NOT NULL COMMENT '任务名称',
    batch          VARCHAR(80)           DEFAULT NULL COMMENT '申报批次',
    exec_mode      VARCHAR(20)  NOT NULL DEFAULT 'MANUAL' COMMENT '执行方式 MANUAL/TIMER/AUTO',
    publish_status VARCHAR(20)  NOT NULL DEFAULT 'DRAFT' COMMENT '发布状态 DRAFT/PUBLISHED/DISABLED',
    exec_status    VARCHAR(20)  NOT NULL DEFAULT 'NOT_STARTED' COMMENT '执行状态 NOT_STARTED/RUNNING/INTERRUPTED/COMPLETED',
    project_count  INT          NOT NULL DEFAULT 0 COMMENT '项目数',
    exec_round     VARCHAR(50)           DEFAULT NULL COMMENT '执行轮次描述',
    dept_id        BIGINT                DEFAULT NULL COMMENT '归属部门（数据权限）',
    create_by      BIGINT                DEFAULT NULL COMMENT '创建人',
    remark         VARCHAR(500)          DEFAULT NULL COMMENT '备注',
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_task_dept (dept_id),
    KEY idx_task_status (publish_status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT 'AI 审核任务';

CREATE TABLE biz_task_project (
    task_id    BIGINT NOT NULL,
    project_id BIGINT NOT NULL,
    PRIMARY KEY (task_id, project_id),
    KEY idx_tp_project (project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '任务项目关联';

-- 任务管理按钮权限
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(1101, 11, '新建任务', 'B', NULL, NULL, 'task:create', NULL, 1, 0, 1),
(1102, 11, '编辑任务', 'B', NULL, NULL, 'task:update', NULL, 2, 0, 1),
(1103, 11, '发布/停用任务', 'B', NULL, NULL, 'task:publish', NULL, 3, 0, 1),
(1104, 11, '删除任务', 'B', NULL, NULL, 'task:delete', NULL, 4, 0, 1);

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 1101), (1, 1102), (1, 1103), (1, 1104),
(4, 1101), (4, 1102), (4, 1103), (4, 1104);

-- 演示项目数据
INSERT INTO biz_project (project_code, project_name, region, batch, unit, project_type, fund_field, maturity) VALUES
('3401002026001', '城东区产业园区基础设施建设项目', '城东区', '发行申报·2026年第3批次', '城东开发区管委会', '园区基础设施', '产业园区基础设施领域', 100),
('3401002026002', '市本级保障性安居工程配套项目', '市本级', '需求申报·2026年第3批次', '市住建局', '保障性安居工程', '保障性安居领域', 33),
('3401002026003', '市水务集团污水处理厂扩建工程', '市本级', '发行申报·2026年第4批次', '市水务集团', '市政基础设施', '污水垃圾处理', 33),
('3401002026004', '城东区智慧停车场建设项目', '城东区', '发行申报·2026年第4批次', '城东开发区管委会', '市政基础设施', '市政基础设施领域', 67),
('3401002026005', '市住建局老旧小区改造项目', '市本级', '发行申报·2026年第3批次', '市住建局', '保障性安居工程', '保障性安居领域', 100),
('3401002026006', '城东开发区标准厂房及配套设施项目', '城东区', '需求申报·2026年第4批次', '城东开发区管委会', '园区基础设施', '产业园区基础设施领域', 67),
('3401002026007', '市本级综合管廊二期工程', '市本级', '发行申报·2026年第3批次', '市住建局', '市政基础设施', '市政基础设施领域', 33),
('3401002026008', '城东区供水管网改造工程', '城东区', '发行申报·2026年第4批次', '市水务集团', '市政基础设施', '市政基础设施领域', 100);
