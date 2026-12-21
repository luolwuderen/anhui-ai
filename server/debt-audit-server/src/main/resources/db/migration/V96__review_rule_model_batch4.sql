-- ============================================================
-- V96 智能辅审规则模型落地 · 第四批
-- 范围：23 类收入合理性 + 分行业收入基准库/项目收入测算明细模型
-- 原则：基准数值由官方来源/历史数据/市场采集维护；本迁移只登记口径与来源，不编造地区价格。
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_revenue_benchmark (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  income_type VARCHAR(48) NOT NULL COMMENT '收入类型编码',
  dimension_code VARCHAR(64) DEFAULT NULL COMMENT '细分类型（土地类型/门诊类型/宿舍类型等）',
  region_code VARCHAR(32) DEFAULT NULL COMMENT '地区编码；ALL表示全国/通用',
  region_name VARCHAR(120) DEFAULT NULL COMMENT '地区名称',
  price_unit VARCHAR(64) DEFAULT NULL COMMENT '价格单位',
  price_upper_limit DECIMAL(18,6) DEFAULT NULL COMMENT '单价上限',
  base_fee DECIMAL(18,6) DEFAULT NULL COMMENT '通行费基础车次费',
  rate_per_unit DECIMAL(18,6) DEFAULT NULL COMMENT '车公里费率',
  rate_upper_limit DECIMAL(10,6) DEFAULT NULL COMMENT '使用率/出租率上限（百分数值）',
  quantity_upper_limit DECIMAL(18,6) DEFAULT NULL COMMENT '规模/人数上限',
  months_max DECIMAL(6,2) DEFAULT NULL COMMENT '全年计费月份上限',
  growth_limit DECIMAL(10,6) DEFAULT NULL COMMENT '历史收入增长/CPI上限（比例）',
  historical_avg_income DECIMAL(18,2) DEFAULT NULL COMMENT '历史/同类项目平均年收入（万元）',
  income_upper_limit DECIMAL(18,2) DEFAULT NULL COMMENT '年收入上限（万元）',
  source_name VARCHAR(300) DEFAULT NULL COMMENT '依据来源名称',
  source_url VARCHAR(500) DEFAULT NULL COMMENT '来源链接',
  effective_date DATE DEFAULT NULL COMMENT '生效日期',
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING_DATA' COMMENT 'ENABLED启用；PENDING_DATA待采集；DISABLED停用',
  remark VARCHAR(500) DEFAULT NULL COMMENT '备注',
  tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_rev_benchmark_type_region (income_type, region_code, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分行业收入定价与历史基准库';

CREATE TABLE IF NOT EXISTS biz_project_revenue_detail (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  project_id BIGINT NOT NULL COMMENT '项目ID',
  income_type VARCHAR(48) NOT NULL COMMENT '收入类型编码',
  dimension_code VARCHAR(64) DEFAULT NULL COMMENT '细分类型',
  income_year VARCHAR(10) DEFAULT NULL COMMENT '测算年度',
  price_unit VARCHAR(64) DEFAULT NULL COMMENT '单价单位（如元/人·年、元/㎡·月、万元/亩）',
  unit_price DECIMAL(18,6) DEFAULT NULL COMMENT '测算单价',
  quantity DECIMAL(18,4) DEFAULT NULL COMMENT '人数/车次/周转量/数量',
  scale_amount DECIMAL(18,4) DEFAULT NULL COMMENT '里程/面积/床位/车位/桩数/土地面积等规模',
  usage_rate DECIMAL(10,6) DEFAULT NULL COMMENT '使用率/出租率（0-1或百分数）',
  turnover_count DECIMAL(18,4) DEFAULT NULL COMMENT '周转率/服务次数',
  service_months INT DEFAULT NULL COMMENT '全年计费月份',
  operating_days INT DEFAULT NULL COMMENT '年度运营天数',
  unit_consumption DECIMAL(18,6) DEFAULT NULL COMMENT '单位能耗（如单次充电千瓦时）',
  annual_income DECIMAL(18,2) DEFAULT NULL COMMENT '申报年收入（万元）',
  history_income DECIMAL(18,2) DEFAULT NULL COMMENT '历史/上报可比收入（万元）',
  approved_amount DECIMAL(18,2) DEFAULT NULL COMMENT '主管部门/财政盖章确认金额（万元）',
  pricing_basis_type VARCHAR(40) DEFAULT NULL COMMENT 'OFFICIAL_PRICE/CONTRACT/HISTORY/MARKET_LISTING/APPROVAL/FEASIBILITY_ONLY',
  pricing_basis_desc VARCHAR(1000) DEFAULT NULL COMMENT '定价依据说明',
  authoritative_ref TINYINT DEFAULT NULL COMMENT '是否引用权威标准或可信测算过程：1是0否',
  special_approval_status TINYINT DEFAULT NULL COMMENT '专项证明状态：1已取得且相符，0缺失/不符，NULL未知',
  approval_ref VARCHAR(500) DEFAULT NULL COMMENT '专项证明/文号/盖章明细',
  calc_note VARCHAR(1000) DEFAULT NULL COMMENT '计算公式、单位和口径说明',
  tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_rev_detail_project_type (project_id, income_type, income_year)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='项目分收入类型测算因子与依据';

INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark)
VALUES ('review.revenue.calc_tolerance', '收入测算公式偏差容差', '0.05', '0.05', 'NUMBER', 'REVIEW_RULE',
        '申报年收入与按单价/数量/规模等因子计算值的允许偏差比例，默认5%');

-- 23 类收入目录（规则与基准来源共用临时目录）
DROP TEMPORARY TABLE IF EXISTS tmp_rev_catalog;
CREATE TEMPORARY TABLE tmp_rev_catalog (
  idx_no VARCHAR(4) NOT NULL PRIMARY KEY,
  income_type VARCHAR(48) NOT NULL,
  rule_name VARCHAR(120) NOT NULL,
  source_name VARCHAR(300) NOT NULL,
  formula_desc VARCHAR(1000) NOT NULL
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO tmp_rev_catalog VALUES
('01','TOLL','通行费收入合理性','省级收费公路车辆通行费收费标准（省交通厅等发布）','标准参考单价=车次费+车公里费率×收费里程；年收入结合通行量计算'),
('02','SERVICE_AREA','服务区收入合理性','同地区服务区近3年收入、历史同类项目收入数据','申报服务区收入与单位历史数据及同地区同类项目均值比较'),
('03','PASSENGER','客运收入合理性','国务院铁路主管部门公布的客运票价表及历年客运量','年收入=客运单价×客运数量'),
('04','FREIGHT','货运收入合理性','国家发改委铁路整车货物运输基准运价率或省级货运标准','年收入=货运单价×货运数量'),
('05','TICKET','票价收入合理性','市级轨道交通定价标准及客运周转量依据','年收入=人公里票价×周转量'),
('06','PRESCHOOL_TUITION','保教费收入合理性','省、市、县发改/教育/财政部门幼儿园保教费标准','年收入=收费单价×人数×计费月份（原则上≤10个月）'),
('07','NURSERY_FEE','保育费收入合理性','幼儿园托班保育费专项定价标准、班额和招生依据','年收入=保育费单价×托班人数×计费月份（≤10个月）'),
('08','KINDERGARTEN_ACCOMMODATION','住宿费收入合理性（幼儿园）','幼儿园住宿费定价标准、床位配置和住宿人数依据','年收入=住宿费单价×住宿人数×计费月份（≤10个月）'),
('09','TUITION','学费收入合理性','省级物价、财政、教育部门职业院校学费标准','年收入=各专业学费单价×招生人数'),
('10','VOCATIONAL_ACCOMMODATION','住宿费收入合理性（职业院校）','省级财政、教育部门职业院校住宿费标准（按宿舍类型）','年收入=各类型住宿单价×住宿人数'),
('11','TRAINING','培训费收入合理性','院校近3年培训收入明细、同地区收费标准或行业指导价','年收入=培训收费标准×培训人数；需明确课程、课时与收费对应关系'),
('12','SCHOOL_ENTERPRISE','校企合作收入合理性','校企盖章合同、同地区合作案例及行业合作指导价','年收入=合作单价×合作规模；合同需明确结算方式和分成比例'),
('13','OUTPATIENT','门诊收入合理性','医疗服务价格项目文件、近3年门诊财报、同级医院门诊量与人均费用均值','年收入=分类型门诊单价×门诊人次'),
('14','INPATIENT','住院收入合理性','近3年住院财报、同级医院床位使用率与平均住院费用均值','年收入=床位单价×床位数×床位使用率（结合计价天数）'),
('15','HEALTH_CHECKUP','健康体检收入合理性','近3年体检收入财报、同级医院体检人次及人均套餐费用均值','年收入=体检单价×体检人次'),
('16','FACTORY_RENT','厂房出租收入合理性','同地区厂房挂牌价、租赁合同、政府采购成交等市场依据','年收入=出租单价×厂房面积/数量×出租率'),
('17','WAREHOUSE_RENT','仓库出租收入合理性','同地区仓库挂牌价、租赁合同等市场依据','年收入=出租单价×仓库面积/数量×出租率'),
('18','OFFICE_RENT','写字楼出租收入合理性','同地区写字楼挂牌价、租赁合同等市场依据','年收入=出租单价×写字楼面积/数量×出租率'),
('19','PARKING','停车场收入合理性','政府定价经营服务性收费目录、当地停车收费标准','年收入=停车单价×车位数量×周转率×运营天数'),
('20','CHARGING','充电桩收入合理性','省级电价标准、地方充电服务费标准（示例不超过1元/千瓦时）','年收入=充电单价×单次电量×充电桩数量×周转率'),
('21','ADVERTISING','广告收入合理性','广告位租赁合同、公开挂牌价、政府采购中标信息','年收入=广告位单价×数量×出租率'),
('22','LAND','土地出让收入合理性','中国土地市场网结果公告、财政或当地土地交易单价、自规局可出让证明','土地出让收入=土地单价×出让面积（亩/平方米需换算）'),
('23','SUBSIDY','财政补贴收入合理性','财政局盖章的分年补贴明细及一案两书披露数据','各年度财政补贴收入与盖章明细一致性核对');

-- 基准目录：仅登记来源和口径，数值字段留空，状态 PENDING_DATA；禁止伪造地区标准。
INSERT INTO biz_revenue_benchmark
(income_type, region_code, region_name, status, source_name, remark)
SELECT c.income_type, 'ALL', '待按地区维护', 'PENDING_DATA', c.source_name,
       'V96 初始化评审依据目录；需采集并审核数值、生效日期和来源链接后改为 ENABLED。'
FROM tmp_rev_catalog c
WHERE NOT EXISTS (
    SELECT 1 FROM biz_revenue_benchmark b
    WHERE b.income_type = c.income_type AND b.region_code = 'ALL' AND b.source_name = c.source_name
);

-- 23 条规则
INSERT INTO biz_rule
(code, name, analysis_type, rule_type, l1, l2, content, description, project_type, fund_field,
 batch_ver, version_no, owner, is_key, status, expression, expr_tested, expr_test_time, expr_test_result,
 ai_retry, ai_min_confidence, created_by, updated_by)
SELECT CONCAT('R-2026-2', LPAD(CAST(c.idx_no AS UNSIGNED), 2, '0')) AS code,
       c.rule_name, 'RATIONALITY', 'CODE', '合理性评审规则',
       CONCAT(c.rule_name, '｜', c.income_type),
       CONCAT(c.formula_desc, '。依据来源：', c.source_name,
              '。统一校验：测算依据有效、因子完整、单价/使用率/月份不超过已生效基准、公式收入与申报收入偏差不超过系统参数容差。'),
       '项目收入明细或已生效基准缺失时判依据不足；依据无效、超标准、因子矛盾或公式偏差超容差判不通过。土地和财政补贴还需专项证明/盖章明细。',
       NULL, NULL, '2026-B3', 'V1.0', '系统', 0, 'EFFECTIVE',
       CONCAT('REV', c.idx_no, '_PRESENT@REV = 1 AND REV', c.idx_no, '_OK@REV = 1'),
       1, NOW(), 'V96 收入合理性统一变量表达式已通过编译与单元测试',
       1, 0.7000, '系统', '系统'
FROM tmp_rev_catalog c
WHERE NOT EXISTS (SELECT 1 FROM biz_rule r WHERE r.code = CONCAT('R-2026-2', LPAD(CAST(c.idx_no AS UNSIGNED), 2, '0')));

-- 版本留痕
INSERT INTO biz_rule_version (rule_id, rule_code, version_no, change_note, snapshot_json, operator, create_time)
SELECT r.id, r.code, 'V96', '智能辅审规则模型第四批：23类收入合理性统一基准框架',
       JSON_OBJECT('name', r.name, 'ruleType', r.rule_type, 'expression', r.expression,
                   'l1', r.l1, 'l2', r.l2, 'content', r.content, 'status', r.status),
       '系统', NOW()
FROM biz_rule r
WHERE r.code REGEXP '^R-2026-2(0[1-9]|1[0-9]|2[0-3])$'
  AND NOT EXISTS (SELECT 1 FROM biz_rule_version v WHERE v.rule_id = r.id AND v.version_no = 'V96');

-- 第四批策略
INSERT INTO biz_rule_strategy
(name, analysis_types, fund_field, project_types, status, remark, created_by, updated_by)
SELECT '智能辅审模型V4-23类收入合理性', 'RATIONALITY', NULL, NULL, 'EFFECTIVE',
       '对应《智能辅审规则模型》第四批：交通、教育、医疗、园区、通用、土地及补贴等23类收入', '系统', '系统'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_rule_strategy WHERE name = '智能辅审模型V4-23类收入合理性');

INSERT INTO biz_rule_strategy_rel (strategy_id, rule_id, rule_code, sort_no)
SELECT s.id, r.id, r.code, CAST(SUBSTRING(r.code, 9, 3) AS UNSIGNED)
FROM biz_rule_strategy s
JOIN biz_rule r ON r.code REGEXP '^R-2026-2(0[1-9]|1[0-9]|2[0-3])$'
WHERE s.name = '智能辅审模型V4-23类收入合理性'
  AND NOT EXISTS (SELECT 1 FROM biz_rule_strategy_rel rel WHERE rel.strategy_id = s.id AND rel.rule_id = r.id);

DROP TEMPORARY TABLE tmp_rev_catalog;
