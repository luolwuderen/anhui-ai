-- ============================================================
-- V8 项目导入与一户式档案
-- 1. 待评审项目候选池（从一体化债务模块抽取 / Excel 导入）
-- 2. 项目一户式：基本档案 + 前期准备 + 收支预算 + 本次申报 + 附件
-- 3. 项目导入/删除按钮权限
-- 全部采用可重复执行写法，避免固定 ID 冲突
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_project_candidate (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    project_code VARCHAR(50)  NOT NULL COMMENT '项目编码',
    project_name VARCHAR(200) NOT NULL COMMENT '项目名称',
    region       VARCHAR(50)           DEFAULT NULL COMMENT '区划',
    batch        VARCHAR(80)           DEFAULT NULL COMMENT '申报批次',
    unit         VARCHAR(100)          DEFAULT NULL COMMENT '申报单位',
    project_type VARCHAR(50)           DEFAULT NULL COMMENT '项目类型',
    fund_field   VARCHAR(80)           DEFAULT NULL COMMENT '资金投向领域',
    apply_amount DECIMAL(14, 2) NOT NULL DEFAULT 0 COMMENT '申请金额（万元）',
    source       VARCHAR(20)  NOT NULL DEFAULT 'DEBT' COMMENT '来源 DEBT/EXCEL',
    imported     TINYINT      NOT NULL DEFAULT 0 COMMENT '是否已导入',
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_candidate_code (project_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '待评审项目候选池';

CREATE TABLE IF NOT EXISTS biz_project_archive (
    project_id    BIGINT        NOT NULL,
    dept          VARCHAR(100)           DEFAULT NULL COMMENT '主管部门',
    invest_amount DECIMAL(14, 2) NOT NULL DEFAULT 0 COMMENT '项目总投资（万元）',
    bond_term     VARCHAR(60)            DEFAULT NULL COMMENT '债券期限',
    build_status  VARCHAR(30)            DEFAULT NULL COMMENT '建设状态',
    start_date    VARCHAR(20)            DEFAULT NULL COMMENT '开工日期',
    annual_cost   VARCHAR(200)           DEFAULT NULL COMMENT '运营成本说明',
    coverage      VARCHAR(200)           DEFAULT NULL COMMENT '本息覆盖倍数说明',
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '项目一户式基本档案';

CREATE TABLE IF NOT EXISTS biz_project_approval (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    project_id BIGINT       NOT NULL,
    item_name  VARCHAR(120) NOT NULL COMMENT '手续名称',
    doc_no     VARCHAR(120)          DEFAULT NULL COMMENT '文号',
    item_date  VARCHAR(60)           DEFAULT NULL COMMENT '日期/有效期',
    status     VARCHAR(20)           DEFAULT NULL COMMENT '已上传/未上传',
    sort       INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_approval_project (project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '项目前期准备手续';

CREATE TABLE IF NOT EXISTS biz_project_income (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    project_id  BIGINT       NOT NULL,
    year        VARCHAR(10)           DEFAULT NULL COMMENT '年度',
    source_name VARCHAR(120)          DEFAULT NULL COMMENT '收入来源',
    amount_text VARCHAR(60)           DEFAULT NULL COMMENT '预测金额',
    sort        INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_income_project (project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '项目收支预算-收入测算';

CREATE TABLE IF NOT EXISTS biz_project_declare (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    project_id BIGINT       NOT NULL,
    item_label VARCHAR(80)           DEFAULT NULL COMMENT '申报项',
    item_value VARCHAR(300)          DEFAULT NULL COMMENT '申报内容',
    sort       INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_declare_project (project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '项目本次申报信息';

CREATE TABLE IF NOT EXISTS biz_project_record (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    project_id  BIGINT       NOT NULL,
    occurred_at VARCHAR(30)           DEFAULT NULL COMMENT '发生时间',
    content     VARCHAR(300)          DEFAULT NULL COMMENT '事项',
    tag_color   VARCHAR(20)           DEFAULT NULL COMMENT '标签颜色',
    tag_text    VARCHAR(30)           DEFAULT NULL COMMENT '标签文本',
    sort        INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_record_project (project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '项目申报记录';

CREATE TABLE IF NOT EXISTS biz_project_file (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    project_id    BIGINT       NOT NULL,
    file_name     VARCHAR(200)          DEFAULT NULL COMMENT '文件名',
    file_size     VARCHAR(30)           DEFAULT NULL COMMENT '文件大小',
    required_flag TINYINT      NOT NULL DEFAULT 0 COMMENT '是否必传',
    uploaded_flag TINYINT      NOT NULL DEFAULT 1 COMMENT '是否已上传',
    sort          INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_file_project (project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '项目一户式附件';

-- ============================================================
-- 按钮权限：导入项目 / 删除项目
-- ============================================================
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(1105, 11, '导入项目', 'B', NULL, NULL, 'project:import', NULL, 5, 0, 1),
(1106, 11, '删除项目', 'B', NULL, NULL, 'project:delete', NULL, 6, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 1105), (1, 1106),
(4, 1105), (4, 1106);

-- ============================================================
-- 演示数据：待评审项目候选池（模拟一体化债务模块推送）
-- ============================================================
INSERT INTO biz_project_candidate (project_code, project_name, region, batch, unit, project_type, fund_field, apply_amount, source, imported)
SELECT '3401002026009', '片区路网改造工程', '市本级', '发行申报·2026年第4批次', '市交通局', '市政基础设施', '交通基础设施领域', 33000, 'DEBT', 0 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_project_candidate WHERE project_code = '3401002026009');

INSERT INTO biz_project_candidate (project_code, project_name, region, batch, unit, project_type, fund_field, apply_amount, source, imported)
SELECT '3401002026010', '农产品冷链物流园', '城东区', '发行申报·2026年第4批次', '市农业农村局', '园区基础设施', '产业园区基础设施领域', 19800, 'DEBT', 0 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_project_candidate WHERE project_code = '3401002026010');

INSERT INTO biz_project_candidate (project_code, project_name, region, batch, unit, project_type, fund_field, apply_amount, source, imported)
SELECT '3401002026011', '职业教育实训基地', '市本级', '需求申报·2026年第3批次', '市教育局', '社会事业', '社会事业领域', 12500, 'DEBT', 0 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_project_candidate WHERE project_code = '3401002026011');

-- ============================================================
-- 演示数据：三个项目的完整一户式档案
-- ============================================================
INSERT INTO biz_project_archive (project_id, dept, invest_amount, bond_term, build_status, start_date, annual_cost, coverage)
SELECT p.id, '市发展和改革委员会', 45300, '20 年（含建设期 2 年）', '在建', '2025-06',
       '年均运营成本 1,680 万元（物业管理、设备维护、能耗）',
       '1.26（财评报告 P7 测算值，高于监管参考线 1.2）'
FROM biz_project p
WHERE p.project_code = '3401002026001'
  AND NOT EXISTS (SELECT 1 FROM biz_project_archive a WHERE a.project_id = p.id);

INSERT INTO biz_project_archive (project_id, dept, invest_amount, bond_term, build_status, start_date, annual_cost, coverage)
SELECT p.id, '市住房和城乡建设局', 24800, '15 年（含建设期 1 年）', '在建', '2025-09',
       '年均运营成本 520 万元',
       '1.13（低于监管参考线 1.2，AI 已提示风险）'
FROM biz_project p
WHERE p.project_code = '3401002026002'
  AND NOT EXISTS (SELECT 1 FROM biz_project_archive a WHERE a.project_id = p.id);

INSERT INTO biz_project_archive (project_id, dept, invest_amount, bond_term, build_status, start_date, annual_cost, coverage)
SELECT p.id, '市水务局', 68000, '30 年（含建设期 3 年）', '在建', '2024-11',
       '年均运营成本 4,120 万元（电耗、药剂、污泥处置）',
       '1.09（低于监管参考线 1.2，触发一票否决规则 R-2026-018）'
FROM biz_project p
WHERE p.project_code = '3401002026003'
  AND NOT EXISTS (SELECT 1 FROM biz_project_archive a WHERE a.project_id = p.id);

-- 前期准备手续
INSERT INTO biz_project_approval (project_id, item_name, doc_no, item_date, status, sort)
SELECT p.id, d.item_name, d.doc_no, d.item_date, d.status, d.sort
FROM biz_project p
JOIN (
    SELECT '3401002026001' AS code, '项目立项批复' AS item_name, '城发改审〔2025〕28 号' AS doc_no, '2025-03-12' AS item_date, '已上传' AS status, 1 AS sort
    UNION ALL SELECT '3401002026001', '可行性研究报告批复', '城发改审〔2025〕35 号', '2025-04-18', '已上传', 2
    UNION ALL SELECT '3401002026001', '建设用地规划许可证', '地字第 2025-041 号', '2025-05-20', '已上传', 3
    UNION ALL SELECT '3401002026001', '建设工程规划许可证', '建字第 2025-067 号', '2025-06-03', '已上传', 4
    UNION ALL SELECT '3401002026001', '建筑工程施工许可证', '施许〔2025〕112 号', '有效期至 2027-03', '已上传', 5
    UNION ALL SELECT '3401002026001', '国有土地使用证 / 不动产权证', '城国用〔2025〕第 089 号', '2025-05-28', '已上传', 6
    UNION ALL SELECT '3401002026002', '项目立项批复', '城住建审〔2025〕77 号', '2025-06-30', '已上传', 1
    UNION ALL SELECT '3401002026002', '可行性研究报告批复', '城发改审〔2025〕92 号', '2025-07-25', '已上传', 2
    UNION ALL SELECT '3401002026002', '建筑工程施工许可证', '施许〔2025〕203 号', '有效期至 2026-12', '已上传', 3
    UNION ALL SELECT '3401002026002', '建设用地规划许可证', '—', '—', '未上传', 4
    UNION ALL SELECT '3401002026003', '项目立项批复', '城水务审〔2024〕56 号', '2024-08-15', '已上传', 1
    UNION ALL SELECT '3401002026003', '可行性研究报告批复', '城发改审〔2024〕110 号', '2024-09-22', '已上传', 2
    UNION ALL SELECT '3401002026003', '建设用地规划许可证', '地字第 2024-118 号', '2024-10-30', '已上传', 3
    UNION ALL SELECT '3401002026003', '建设工程规划许可证', '建字第 2025-012 号', '2025-01-15', '已上传', 4
    UNION ALL SELECT '3401002026003', '建筑工程施工许可证', '施许〔2024〕356 号', '有效期至 2028-06', '已上传', 5
    UNION ALL SELECT '3401002026003', '国有土地使用证 / 不动产权证', '城国用〔2024〕第 233 号', '2024-11-02', '已上传', 6
) d ON d.code = p.project_code
WHERE NOT EXISTS (
    SELECT 1 FROM biz_project_approval a WHERE a.project_id = p.id AND a.item_name = d.item_name
);

-- 收入测算
INSERT INTO biz_project_income (project_id, year, source_name, amount_text, sort)
SELECT p.id, d.year, d.source_name, d.amount_text, d.sort
FROM biz_project p
JOIN (
    SELECT '3401002026001' AS code, '2026' AS year, '厂房租金' AS source_name, '3,120 万元' AS amount_text, 1 AS sort
    UNION ALL SELECT '3401002026001', '2026', '园区服务费', '480 万元', 2
    UNION ALL SELECT '3401002026001', '2026', '停车位收入', '160 万元', 3
    UNION ALL SELECT '3401002026001', '2027', '厂房租金', '3,744 万元', 4
    UNION ALL SELECT '3401002026001', '2027', '园区服务费', '576 万元', 5
    UNION ALL SELECT '3401002026001', '2027', '停车位收入', '192 万元', 6
    UNION ALL SELECT '3401002026002', '2026', '小区物业经营收入', '620 万元', 1
    UNION ALL SELECT '3401002026002', '2026', '停车场经营收入', '380 万元', 2
    UNION ALL SELECT '3401002026002', '2027', '小区物业经营收入', '680 万元', 3
    UNION ALL SELECT '3401002026002', '2027', '停车场经营收入', '410 万元', 4
    UNION ALL SELECT '3401002026003', '2026', '污水处理费', '5,860 万元', 1
    UNION ALL SELECT '3401002026003', '2026', '中水回用收入', '420 万元', 2
    UNION ALL SELECT '3401002026003', '2027', '污水处理费', '6,150 万元', 3
    UNION ALL SELECT '3401002026003', '2027', '中水回用收入', '450 万元', 4
    UNION ALL SELECT '3401002026003', '2027', '污泥处置收入', '280 万元', 5
) d ON d.code = p.project_code
WHERE NOT EXISTS (
    SELECT 1 FROM biz_project_income i WHERE i.project_id = p.id AND i.year = d.year AND i.source_name = d.source_name
);

-- 本次申报
INSERT INTO biz_project_declare (project_id, item_label, item_value, sort)
SELECT p.id, d.item_label, d.item_value, d.sort
FROM biz_project p
JOIN (
    SELECT '3401002026001' AS code, '申报批次' AS item_label, '2026 年第 3 批次（在建项目）' AS item_value, 1 AS sort
    UNION ALL SELECT '3401002026001', '本次申请金额', '28,500 万元', 2
    UNION ALL SELECT '3401002026001', '债券期限', '20 年', 3
    UNION ALL SELECT '3401002026001', '偿还来源', '项目运营收益 + 园区土地出让收益统筹', 4
    UNION ALL SELECT '3401002026002', '申报批次', '2026 年第 3 批次（在建项目）', 1
    UNION ALL SELECT '3401002026002', '本次申请金额', '15,200 万元', 2
    UNION ALL SELECT '3401002026002', '债券期限', '15 年', 3
    UNION ALL SELECT '3401002026002', '偿还来源', '小区经营性收入 + 市级财政统筹', 4
    UNION ALL SELECT '3401002026003', '申报批次', '2026 年第 3 批次（在建项目）', 1
    UNION ALL SELECT '3401002026003', '本次申请金额', '42,000 万元', 2
    UNION ALL SELECT '3401002026003', '债券期限', '30 年', 3
    UNION ALL SELECT '3401002026003', '偿还来源', '污水处理费（政府性基金预算）', 4
) d ON d.code = p.project_code
WHERE NOT EXISTS (
    SELECT 1 FROM biz_project_declare x WHERE x.project_id = p.id AND x.item_label = d.item_label
);

-- 申报记录
INSERT INTO biz_project_record (project_id, occurred_at, content, tag_color, tag_text, sort)
SELECT p.id, d.occurred_at, d.content, d.tag_color, d.tag_text, d.sort
FROM biz_project p
JOIN (
    SELECT '3401002026001' AS code, '2026-11-05 09:12' AS occurred_at, '申报单位提交申报材料（8 个附件）' AS content, 'green' AS tag_color, '已提交' AS tag_text, 1 AS sort
    UNION ALL SELECT '3401002026001', '2026-11-08 10:30', '主管部门形式审查通过', 'green', '已通过', 2
    UNION ALL SELECT '3401002026001', '2026-11-10 15:02', '债务模块标记"待评审"，推送至 AI 智能体', 'blue', '评审中', 3
    UNION ALL SELECT '3401002026001', '2026-11-12 16:52', 'AI 智能审核完成：建议通过（14 通过 / 1 依据不足）', 'amber', '待人工复核', 4
    UNION ALL SELECT '3401002026002', '2026-11-05 10:02', '申报单位提交申报材料（7 个附件）', 'green', '已提交', 1
    UNION ALL SELECT '3401002026002', '2026-11-10 15:02', '债务模块标记"待评审"，推送至 AI 智能体', 'blue', '评审中', 2
    UNION ALL SELECT '3401002026002', '2026-11-12 16:31', 'AI 智能审核完成：依据不足（用地规划许可缺失）', 'amber', '待人工复核', 3
    UNION ALL SELECT '3401002026003', '2026-11-05 08:45', '申报单位提交申报材料（9 个附件）', 'green', '已提交', 1
    UNION ALL SELECT '3401002026003', '2026-11-10 15:20', '债务模块标记"待评审"，推送至 AI 智能体', 'blue', '评审中', 2
    UNION ALL SELECT '3401002026003', '2026-11-12 15:48', 'AI 智能审核完成：建议不通过（本息覆盖倍数 1.09 < 1.2）', 'red', '待人工复核', 3
) d ON d.code = p.project_code
WHERE NOT EXISTS (
    SELECT 1 FROM biz_project_record r WHERE r.project_id = p.id AND r.occurred_at = d.occurred_at
);

-- 附件
INSERT INTO biz_project_file (project_id, file_name, file_size, required_flag, uploaded_flag, sort)
SELECT p.id, d.file_name, d.file_size, d.required_flag, 1, d.sort
FROM biz_project p
JOIN (
    SELECT '3401002026001' AS code, '项目实施方案.pdf' AS file_name, '2.8 MB' AS file_size, 1 AS required_flag, 1 AS sort
    UNION ALL SELECT '3401002026001', '财务评估报告.pdf', '1.5 MB', 1, 2
    UNION ALL SELECT '3401002026001', '法律意见书.pdf', '0.9 MB', 1, 3
    UNION ALL SELECT '3401002026001', '项目信息表.xlsx', '86 KB', 1, 4
    UNION ALL SELECT '3401002026001', '项目立项批复.pdf', '1.1 MB', 0, 5
    UNION ALL SELECT '3401002026001', '可行性研究报告.pdf', '4.2 MB', 0, 6
    UNION ALL SELECT '3401002026002', '项目实施方案.pdf', '1.9 MB', 1, 1
    UNION ALL SELECT '3401002026002', '财务评估报告.pdf', '1.2 MB', 1, 2
    UNION ALL SELECT '3401002026002', '法律意见书.pdf', '0.7 MB', 1, 3
    UNION ALL SELECT '3401002026002', '项目信息表.xlsx', '72 KB', 1, 4
    UNION ALL SELECT '3401002026002', '建筑工程施工许可证.pdf', '0.6 MB', 0, 5
    UNION ALL SELECT '3401002026003', '项目实施方案.pdf', '3.4 MB', 1, 1
    UNION ALL SELECT '3401002026003', '财务评估报告.pdf', '2.1 MB', 1, 2
    UNION ALL SELECT '3401002026003', '法律意见书.pdf', '1.0 MB', 1, 3
    UNION ALL SELECT '3401002026003', '项目信息表.xlsx', '95 KB', 1, 4
    UNION ALL SELECT '3401002026003', '项目立项批复.pdf', '0.8 MB', 0, 5
    UNION ALL SELECT '3401002026003', '可行性研究报告.pdf', '5.6 MB', 0, 6
    UNION ALL SELECT '3401002026003', '环评批复.pdf', '1.3 MB', 0, 7
) d ON d.code = p.project_code
WHERE NOT EXISTS (
    SELECT 1 FROM biz_project_file f WHERE f.project_id = p.id AND f.file_name = d.file_name
);
