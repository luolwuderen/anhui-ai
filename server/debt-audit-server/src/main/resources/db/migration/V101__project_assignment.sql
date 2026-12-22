-- ============================================================
-- V101：项目分配、改派流转记录与审核人区划授权（一期）
-- 范围：任务项目粒度分配；不含省市上报/退回状态机。
-- 说明：DDL、角色、菜单、字典、授权均可重复执行；菜单 ID 由库内生成，
--      角色授权按 perm/code 关联，避免固定 ID 冲突。
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_project_assignment (
    id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_id          BIGINT       NOT NULL COMMENT '审核任务 ID',
    project_id       BIGINT       NOT NULL COMMENT '项目 ID',
    tenant_id        BIGINT       NOT NULL DEFAULT 1 COMMENT '租户 ID',
    audit_tier       VARCHAR(16)  NOT NULL DEFAULT 'CITY' COMMENT '任务审核层级：CITY/PROVINCE',
    region_code      VARCHAR(12)  DEFAULT NULL COMMENT '项目区划编码快照',
    region_name      VARCHAR(100) DEFAULT NULL COMMENT '项目区划名称快照',
    assignee_id      BIGINT       NOT NULL COMMENT '当前审核人用户 ID',
    assignee_name    VARCHAR(64)  NOT NULL COMMENT '当前审核人姓名快照',
    assigned_by      BIGINT       DEFAULT NULL COMMENT '最近分配/改派操作人 ID',
    assigned_by_name VARCHAR(64)  DEFAULT NULL COMMENT '最近操作人姓名快照',
    assign_type      VARCHAR(20)  NOT NULL DEFAULT 'SINGLE' COMMENT '最近分配方式：SINGLE/REGION',
    assigned_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近分配时间',
    create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_assignment_task_project (tenant_id, task_id, project_id),
    KEY idx_assignment_assignee (tenant_id, assignee_id),
    KEY idx_assignment_region (tenant_id, region_code),
    KEY idx_assignment_tier (tenant_id, audit_tier),
    KEY idx_assignment_project (project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '任务项目分配当前状态';

CREATE TABLE IF NOT EXISTS biz_project_flow_log (
    id                 BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id          BIGINT      NOT NULL DEFAULT 1 COMMENT '租户 ID',
    task_id             BIGINT      NOT NULL COMMENT '审核任务 ID',
    project_id          BIGINT      NOT NULL COMMENT '项目 ID',
    action              VARCHAR(32) NOT NULL COMMENT '动作：ASSIGN/REASSIGN/REGION_ASSIGN/PROJECT_REMOVED',
    from_assignee_id   BIGINT      DEFAULT NULL COMMENT '原审核人 ID',
    from_assignee_name VARCHAR(64) DEFAULT NULL COMMENT '原审核人姓名',
    to_assignee_id     BIGINT      DEFAULT NULL COMMENT '新审核人 ID',
    to_assignee_name   VARCHAR(64) DEFAULT NULL COMMENT '新审核人姓名',
    region_code        VARCHAR(12) DEFAULT NULL COMMENT '区划编码快照',
    region_name        VARCHAR(100) DEFAULT NULL COMMENT '区划名称快照',
    comment            VARCHAR(500) DEFAULT NULL COMMENT '备注/原因',
    operator_id        BIGINT      DEFAULT NULL COMMENT '操作人 ID',
    operator_name      VARCHAR(64) DEFAULT NULL COMMENT '操作人姓名',
    create_time        DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (id),
    KEY idx_flow_task_project (tenant_id, task_id, project_id, id),
    KEY idx_flow_assignee (tenant_id, to_assignee_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '项目分配与流转时间线';

CREATE TABLE IF NOT EXISTS biz_reviewer_region (
    id             BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id      BIGINT      NOT NULL DEFAULT 1 COMMENT '租户 ID',
    user_id        BIGINT      NOT NULL COMMENT '审核人用户 ID',
    region_code    VARCHAR(12) NOT NULL COMMENT '可审核区划编码（含下级）',
    reviewer_tier  VARCHAR(16) NOT NULL DEFAULT 'CITY' COMMENT '审核层级池：CITY/PROVINCE',
    create_time    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_reviewer_region (tenant_id, user_id, region_code, reviewer_tier),
    KEY idx_reviewer_region_code (tenant_id, region_code),
    KEY idx_reviewer_region_user (tenant_id, user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '审核人可分配区划授权';

-- 角色（不指定固定 ID）
INSERT INTO sys_role (code, name, data_scope, status, protected_flag, remark)
SELECT 'PROVINCE_ASSIGNER', '省厅项目分配岗', 'ALL', 1, 0, '按区划分配与改派审核项目，查看流转记录'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE code = 'PROVINCE_ASSIGNER');

INSERT INTO sys_role (code, name, data_scope, status, protected_flag, remark)
SELECT 'CITY_REVIEWER', '地市审核人员', 'SELF', 1, 0, '仅处理分配给本人的地市审核项目'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE code = 'CITY_REVIEWER');

INSERT INTO sys_role (code, name, data_scope, status, protected_flag, remark)
SELECT 'PROVINCE_REVIEWER', '省厅审核人员', 'SELF', 1, 0, '仅处理分配给本人的省厅审核项目'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE code = 'PROVINCE_REVIEWER');

-- 项目分配菜单（按 perm/path 判重）
INSERT INTO sys_menu (parent_id, name, type, path, component, perm, icon, sort, visible, status)
SELECT 0, '项目分配', 'C', '/alloc/list', 'alloc/index', 'alloc:list', 'Share', 15, 1, 1
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE perm = 'alloc:list' OR path = '/alloc/list'
);

INSERT INTO sys_menu (parent_id, name, type, path, component, perm, icon, sort, visible, status)
SELECT m.id, '分配项目', 'B', NULL, NULL, 'alloc:assign', NULL, 1, 0, 1
FROM sys_menu m
WHERE m.perm = 'alloc:list'
  AND NOT EXISTS (SELECT 1 FROM sys_menu b WHERE b.perm = 'alloc:assign');

INSERT INTO sys_menu (parent_id, name, type, path, component, perm, icon, sort, visible, status)
SELECT m.id, '改派项目', 'B', NULL, NULL, 'alloc:reassign', NULL, 2, 0, 1
FROM sys_menu m
WHERE m.perm = 'alloc:list'
  AND NOT EXISTS (SELECT 1 FROM sys_menu b WHERE b.perm = 'alloc:reassign');

-- 角色授权：系统管理员与省厅分配岗
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM sys_role r
JOIN sys_menu m ON m.perm IN ('alloc:list', 'alloc:assign', 'alloc:reassign')
WHERE r.code IN ('SYS_ADMIN', 'PROVINCE_ASSIGNER');

-- 审核角色：首页、人工确认目录、复核工作台及处理/批量权限
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM sys_role r
JOIN sys_menu m ON m.id = 1
WHERE r.code IN ('CITY_REVIEWER', 'PROVINCE_REVIEWER');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM sys_role r
JOIN sys_menu m ON m.perm IN ('review:workbench', 'review:handle', 'review:batch')
                  OR (m.id = 30 AND m.type = 'M')
WHERE r.code IN ('CITY_REVIEWER', 'PROVINCE_REVIEWER');

-- 分配状态字典
INSERT INTO sys_dict_type (code, name, status, tenant_id)
SELECT 'alloc_flow_status', '项目分配状态', 1, 1
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_type WHERE code = 'alloc_flow_status' AND tenant_id = 1
);

INSERT INTO sys_dict_type (code, name, status, tenant_id)
SELECT 'alloc_flow_action', '项目分配动作', 1, 1
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_type WHERE code = 'alloc_flow_action' AND tenant_id = 1
);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, tenant_id, remark)
SELECT 'alloc_flow_action', seed.code, seed.name, seed.sort, 1, 1, NULL
FROM (
    SELECT 'ASSIGN' AS code, '分配' AS name, 1 AS sort
    UNION ALL SELECT 'REGION_ASSIGN', '按区划分配', 2
    UNION ALL SELECT 'REASSIGN', '改派', 3
    UNION ALL SELECT 'PROJECT_REMOVED', '移出任务清单', 4
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item d
    WHERE d.type_code = 'alloc_flow_action' AND d.code = seed.code AND d.tenant_id = 1
);

INSERT INTO sys_dict_type (code, name, status, tenant_id)
SELECT 'task_data_source', '任务数据来源', 1, 1
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_type WHERE code = 'task_data_source' AND tenant_id = 1
);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, tenant_id, remark)
SELECT 'task_data_source', 'MIDDLE_DB', '中间库', 1, 1, 1, NULL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item
    WHERE type_code = 'task_data_source' AND code = 'MIDDLE_DB' AND tenant_id = 1
);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, tenant_id, remark)
SELECT 'alloc_flow_status', seed.code, seed.name, seed.sort, 1, 1, seed.remark
FROM (
    SELECT 'PENDING' AS code, '待分配' AS name, 1 AS sort, '任务项目尚未分配审核人' AS remark
    UNION ALL SELECT 'AI_PENDING', '待智能审核', 2, '已分配，等待或执行智能审核'
    UNION ALL SELECT 'REVIEW_PENDING', '待人工复核', 3, '智能审核完成，等待审核人复核'
    UNION ALL SELECT 'PROVINCE_REPORTED', '已上报省厅', 4, '预留：省市流转下一期产生'
    UNION ALL SELECT 'RETURNED', '已退回', 5, '预留：省市退回下一期产生'
    UNION ALL SELECT 'REVIEW_DONE', '审核完成', 6, '人工复核已完成'
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item d
    WHERE d.type_code = 'alloc_flow_status' AND d.code = seed.code AND d.tenant_id = 1
);
