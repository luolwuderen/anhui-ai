-- ============================================================
-- V99：对齐 1221 版交互原型的核心菜单信息架构与审核层级字典
-- 说明：仅调整菜单名称、分组、排序和角色可见父节点；
--      试点/验收/AI 运营等扩展菜单保留，不做物理删除。
-- ============================================================

-- 一级/二级菜单命名对齐最新原型
UPDATE sys_menu SET name = '审核任务配置' WHERE id = 11;
UPDATE sys_menu SET name = '工作流引擎管理' WHERE id = 14;
UPDATE sys_menu SET name = '审核指标定义' WHERE id = 181;
UPDATE sys_menu SET name = '人工确认' WHERE id = 30;
UPDATE sys_menu SET name = '人工复核确认' WHERE id = 31;
UPDATE sys_menu SET name = '中间库数据对接' WHERE id = 16;
UPDATE sys_menu SET name = '审核结果推送' WHERE id = 17;

-- 将“项目审核报告管理 / 审核报告模板”归入“人工确认”分组
UPDATE sys_menu
SET parent_id = 30, sort = 2
WHERE id = 41;

UPDATE sys_menu
SET parent_id = 30, sort = 3
WHERE id = 42;

-- 原“项目审核报告”一级目录在子菜单迁移后隐藏，避免出现空分组
UPDATE sys_menu
SET visible = 0
WHERE id = 40;

-- 已有报告权限的角色需要同时看到新的父分组“人工确认”
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT DISTINCT rm.role_id, 30
FROM sys_role_menu rm
WHERE rm.menu_id IN (41, 42);

-- 核心菜单顺序对齐原型：任务 → 工作流 → 指标 → 规则 → 知识库 → 人工确认 → 中间库 → 系统
UPDATE sys_menu SET sort = 10 WHERE id = 10;
UPDATE sys_menu SET sort = 20 WHERE id = 14;
UPDATE sys_menu SET sort = 30 WHERE id = 18;
UPDATE sys_menu SET sort = 40 WHERE id = 19;
UPDATE sys_menu SET sort = 50 WHERE id = 60;
UPDATE sys_menu SET sort = 60 WHERE id = 30;
UPDATE sys_menu SET sort = 70 WHERE id = 16;
UPDATE sys_menu SET sort = 80 WHERE id = 70;
UPDATE sys_menu SET sort = 90 WHERE id = 50;

-- 审核层级字典：任务配置存入 configJson.auditTier，不写死在前端
INSERT INTO sys_dict_type (code, name, status, tenant_id)
SELECT 'task_audit_tier', '审核层级', 1, 1
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_type WHERE code = 'task_audit_tier' AND tenant_id = 1
);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, tenant_id, remark)
SELECT 'task_audit_tier', 'CITY', '地市审核', 1, 1, 1, '地市按区划分配并复核，通过后上报省厅'
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item
    WHERE type_code = 'task_audit_tier' AND code = 'CITY' AND tenant_id = 1
);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, tenant_id, remark)
SELECT 'task_audit_tier', 'PROVINCE', '省厅审核', 2, 1, 1, '省厅集中分配并复核，通过后审核完成'
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item
    WHERE type_code = 'task_audit_tier' AND code = 'PROVINCE' AND tenant_id = 1
);
