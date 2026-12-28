-- ============================================================
-- V113：项目预算/收入明细维护入口与 23 类收入基准维护菜单/字典
-- 说明：
--   1. 不改变 V95/V96 的表结构和规则取数口径，只补齐维护权限、菜单与枚举字典；
--   2. 收入类型与 RevenueEvidenceResolver 的 23 类目录保持一致；
--   3. 菜单/字典均按稳定编码判重，可重复执行。
-- ============================================================

-- 1. 字典类型
INSERT INTO sys_dict_type (code, name, status, tenant_id)
SELECT 'revenue_income_type', '收入明细类型（23类）', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'revenue_income_type' AND tenant_id = 1);

INSERT INTO sys_dict_type (code, name, status, tenant_id)
SELECT 'revenue_pricing_basis', '收入定价依据类型', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'revenue_pricing_basis' AND tenant_id = 1);

INSERT INTO sys_dict_type (code, name, status, tenant_id)
SELECT 'revenue_benchmark_status', '收入基准状态', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'revenue_benchmark_status' AND tenant_id = 1);

INSERT INTO sys_dict_type (code, name, status, tenant_id)
SELECT 'revenue_special_status', '专项证明状态', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'revenue_special_status' AND tenant_id = 1);

-- 2. 23 类收入字典
DROP TEMPORARY TABLE IF EXISTS tmp_revenue_type_dict_113;
CREATE TEMPORARY TABLE tmp_revenue_type_dict_113 (
  sort_no INT NOT NULL PRIMARY KEY,
  code VARCHAR(48) NOT NULL,
  name VARCHAR(100) NOT NULL
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tmp_revenue_type_dict_113 (sort_no, code, name) VALUES
(1,'TOLL','通行费收入'),
(2,'SERVICE_AREA','服务区收入'),
(3,'PASSENGER','客运收入'),
(4,'FREIGHT','货运收入'),
(5,'TICKET','票价收入'),
(6,'PRESCHOOL_TUITION','保教费收入'),
(7,'NURSERY_FEE','保育费收入'),
(8,'KINDERGARTEN_ACCOMMODATION','幼儿园住宿费收入'),
(9,'TUITION','学费收入'),
(10,'VOCATIONAL_ACCOMMODATION','职业院校住宿费收入'),
(11,'TRAINING','培训费收入'),
(12,'SCHOOL_ENTERPRISE','校企合作收入'),
(13,'OUTPATIENT','门诊收入'),
(14,'INPATIENT','住院收入'),
(15,'HEALTH_CHECKUP','健康体检收入'),
(16,'FACTORY_RENT','厂房出租收入'),
(17,'WAREHOUSE_RENT','仓库出租收入'),
(18,'OFFICE_RENT','写字楼出租收入'),
(19,'PARKING','停车场收入'),
(20,'CHARGING','充电桩收入'),
(21,'ADVERTISING','广告收入'),
(22,'LAND','土地出让收入'),
(23,'SUBSIDY','财政补贴收入');

INSERT INTO sys_dict_item (type_code, code, name, sort, status, tenant_id)
SELECT 'revenue_income_type', t.code, t.name, t.sort_no, 1, 1
FROM tmp_revenue_type_dict_113 t
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item d
    WHERE d.type_code = 'revenue_income_type' AND d.code = t.code AND d.tenant_id = 1
);

-- 3. 定价依据/基准状态/专项证明字典
INSERT INTO sys_dict_item (type_code, code, name, sort, status, tenant_id)
SELECT * FROM (
    SELECT 'revenue_pricing_basis' AS type_code, 'OFFICIAL_PRICE' AS code, '官方定价/收费目录' AS name, 1 AS sort, 1 AS status, 1 AS tenant_id
    UNION ALL SELECT 'revenue_pricing_basis','CONTRACT','合同/协议',2,1,1
    UNION ALL SELECT 'revenue_pricing_basis','HISTORY','历史/财报数据',3,1,1
    UNION ALL SELECT 'revenue_pricing_basis','MARKET_LISTING','市场挂牌/成交',4,1,1
    UNION ALL SELECT 'revenue_pricing_basis','APPROVAL','主管部门审批/盖章',5,1,1
    UNION ALL SELECT 'revenue_pricing_basis','FEASIBILITY_ONLY','仅可研测算',6,1,1
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item d
    WHERE d.type_code = seed.type_code AND d.code = seed.code AND d.tenant_id = 1
);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, tenant_id)
SELECT * FROM (
    SELECT 'revenue_benchmark_status' AS type_code, 'PENDING_DATA' AS code, '待采集' AS name, 1 AS sort, 1 AS status, 1 AS tenant_id
    UNION ALL SELECT 'revenue_benchmark_status','ENABLED','已启用',2,1,1
    UNION ALL SELECT 'revenue_benchmark_status','DISABLED','停用',3,1,1
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item d
    WHERE d.type_code = seed.type_code AND d.code = seed.code AND d.tenant_id = 1
);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, tenant_id)
SELECT * FROM (
    SELECT 'revenue_special_status' AS type_code, '1' AS code, '已取得且相符' AS name, 1 AS sort, 1 AS status, 1 AS tenant_id
    UNION ALL SELECT 'revenue_special_status','0','缺失或不符',2,1,1
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item d
    WHERE d.type_code = seed.type_code AND d.code = seed.code AND d.tenant_id = 1
);

DROP TEMPORARY TABLE IF EXISTS tmp_revenue_type_dict_113;

-- 4. 项目预算/收入明细维护按钮（挂“审核任务配置/导入项目”所在项目菜单 ID=11）
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status)
SELECT 1108, 11, '维护项目财务明细', 'B', NULL, NULL, 'project:finance', NULL, 8, 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perm = 'project:finance');

-- 5. 收入基准维护菜单（挂“规则库管理”ID=19）
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status)
SELECT 194, 19, '收入基准维护', 'C', '/rule/benchmark', 'rule/benchmark', 'benchmark:list', 'Coin', 4, 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perm = 'benchmark:list' OR path = '/rule/benchmark');

INSERT INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status)
SELECT 19401, 194, '维护收入基准', 'B', NULL, NULL, 'benchmark:edit', NULL, 1, 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perm = 'benchmark:edit');

-- 6. 授权系统管理员和财政业务用户（与项目导入、规则菜单现有授权角色一致）
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM sys_role r
JOIN sys_menu m ON m.perm IN ('project:finance', 'benchmark:list', 'benchmark:edit')
WHERE r.code IN ('SYS_ADMIN', 'BIZ_USER');
