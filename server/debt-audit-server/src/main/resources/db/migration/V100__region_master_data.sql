-- ============================================================
-- V100 安徽省行政区划主数据与项目区划编码
-- 范围：省/市/区县三级编码树；存量项目按名称、项目编码前缀回填。
-- 说明：区划为公共主数据，不按租户隔离；全部写入与 DDL 可重复执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_region (
    code        VARCHAR(12) NOT NULL COMMENT '行政区划编码',
    name        VARCHAR(50) NOT NULL COMMENT '行政区划名称',
    parent_code VARCHAR(12) NOT NULL DEFAULT '' COMMENT '上级编码，省级为空串',
    level       TINYINT     NOT NULL COMMENT '层级：1省 2市 3区县',
    sort_no     INT         NOT NULL DEFAULT 0 COMMENT '展示排序',
    status      TINYINT     NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
    PRIMARY KEY (code),
    KEY idx_biz_region_parent (parent_code),
    KEY idx_biz_region_level (level)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '行政区划主数据';

INSERT IGNORE INTO biz_region (code, name, parent_code, level, sort_no) VALUES
('340000','安徽省','',1,100),
('340100','合肥市','340000',2,340100),
('340102','瑶海区','340100',3,340102),
('340103','庐阳区','340100',3,340103),
('340104','蜀山区','340100',3,340104),
('340111','包河区','340100',3,340111),
('340121','长丰县','340100',3,340121),
('340122','肥东县','340100',3,340122),
('340123','肥西县','340100',3,340123),
('340124','庐江县','340100',3,340124),
('340181','巢湖市','340100',3,340181),
('340200','芜湖市','340000',2,340200),
('340202','镜湖区','340200',3,340202),
('340203','弋江区','340200',3,340203),
('340207','鸠江区','340200',3,340207),
('340210','湾沚区','340200',3,340210),
('340212','繁昌区','340200',3,340212),
('340223','南陵县','340200',3,340223),
('340281','无为市','340200',3,340281),
('340300','蚌埠市','340000',2,340300),
('340302','龙子湖区','340300',3,340302),
('340303','蚌山区','340300',3,340303),
('340304','禹会区','340300',3,340304),
('340311','淮上区','340300',3,340311),
('340321','怀远县','340300',3,340321),
('340322','五河县','340300',3,340322),
('340323','固镇县','340300',3,340323),
('340400','淮南市','340000',2,340400),
('340402','大通区','340400',3,340402),
('340403','田家庵区','340400',3,340403),
('340404','谢家集区','340400',3,340404),
('340405','八公山区','340400',3,340405),
('340406','潘集区','340400',3,340406),
('340421','凤台县','340400',3,340421),
('340422','寿县','340400',3,340422),
('340500','马鞍山市','340000',2,340500),
('340503','花山区','340500',3,340503),
('340504','雨山区','340500',3,340504),
('340506','博望区','340500',3,340506),
('340521','当涂县','340500',3,340521),
('340522','含山县','340500',3,340522),
('340523','和县','340500',3,340523),
('340600','淮北市','340000',2,340600),
('340602','杜集区','340600',3,340602),
('340603','相山区','340600',3,340603),
('340604','烈山区','340600',3,340604),
('340621','濉溪县','340600',3,340621),
('340700','铜陵市','340000',2,340700),
('340705','铜官区','340700',3,340705),
('340706','义安区','340700',3,340706),
('340711','郊区','340700',3,340711),
('340722','枞阳县','340700',3,340722),
('340800','安庆市','340000',2,340800),
('340802','迎江区','340800',3,340802),
('340803','大观区','340800',3,340803),
('340811','宜秀区','340800',3,340811),
('340822','怀宁县','340800',3,340822),
('340825','太湖县','340800',3,340825),
('340826','宿松县','340800',3,340826),
('340827','望江县','340800',3,340827),
('340828','岳西县','340800',3,340828),
('340881','桐城市','340800',3,340881),
('340882','潜山市','340800',3,340882),
('341000','黄山市','340000',2,341000),
('341002','屯溪区','341000',3,341002),
('341003','黄山区','341000',3,341003),
('341004','徽州区','341000',3,341004),
('341021','歙县','341000',3,341021),
('341022','休宁县','341000',3,341022),
('341023','黟县','341000',3,341023),
('341024','祁门县','341000',3,341024),
('341100','滁州市','340000',2,341100),
('341102','琅琊区','341100',3,341102),
('341103','南谯区','341100',3,341103),
('341122','来安县','341100',3,341122),
('341124','全椒县','341100',3,341124),
('341125','定远县','341100',3,341125),
('341126','凤阳县','341100',3,341126),
('341181','天长市','341100',3,341181),
('341182','明光市','341100',3,341182),
('341200','阜阳市','340000',2,341200),
('341202','颍州区','341200',3,341202),
('341203','颍东区','341200',3,341203),
('341204','颍泉区','341200',3,341204),
('341221','临泉县','341200',3,341221),
('341222','太和县','341200',3,341222),
('341225','阜南县','341200',3,341225),
('341226','颍上县','341200',3,341226),
('341282','界首市','341200',3,341282),
('341300','宿州市','340000',2,341300),
('341302','埇桥区','341300',3,341302),
('341321','砀山县','341300',3,341321),
('341322','萧县','341300',3,341322),
('341323','灵璧县','341300',3,341323),
('341324','泗县','341300',3,341324),
('341500','六安市','340000',2,341500),
('341502','金安区','341500',3,341502),
('341503','裕安区','341500',3,341503),
('341504','叶集区','341500',3,341504),
('341522','霍邱县','341500',3,341522),
('341523','舒城县','341500',3,341523),
('341524','金寨县','341500',3,341524),
('341525','霍山县','341500',3,341525),
('341600','亳州市','340000',2,341600),
('341602','谯城区','341600',3,341602),
('341621','涡阳县','341600',3,341621),
('341622','蒙城县','341600',3,341622),
('341623','利辛县','341600',3,341623),
('341700','池州市','340000',2,341700),
('341702','贵池区','341700',3,341702),
('341721','东至县','341700',3,341721),
('341722','石台县','341700',3,341722),
('341723','青阳县','341700',3,341723),
('341800','宣城市','340000',2,341800),
('341802','宣州区','341800',3,341802),
('341821','郎溪县','341800',3,341821),
('341823','泾县','341800',3,341823),
('341824','绩溪县','341800',3,341824),
('341825','旌德县','341800',3,341825),
('341881','宁国市','341800',3,341881),
('341882','广德市','341800',3,341882);

-- 项目与候选项目补充编码列（可重复执行）
SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project ADD COLUMN region_code VARCHAR(12) DEFAULT NULL COMMENT ''标准行政区划编码'' AFTER region',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project' AND COLUMN_NAME = 'region_code');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_project_candidate ADD COLUMN region_code VARCHAR(12) DEFAULT NULL COMMENT ''标准行政区划编码'' AFTER region',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_candidate' AND COLUMN_NAME = 'region_code');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx := (SELECT IF(COUNT(*) = 0,
    'CREATE INDEX idx_project_region_code ON biz_project (region_code)',
    'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project' AND INDEX_NAME = 'idx_project_region_code');
PREPARE stmt FROM @idx; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx := (SELECT IF(COUNT(*) = 0,
    'CREATE INDEX idx_project_candidate_region_code ON biz_project_candidate (region_code)',
    'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_project_candidate' AND INDEX_NAME = 'idx_project_candidate_region_code');
PREPARE stmt FROM @idx; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 名称完全一致：优先回填
UPDATE biz_project p
JOIN biz_region r ON r.name = p.region
SET p.region_code = r.code
WHERE p.region_code IS NULL;

UPDATE biz_project_candidate c
JOIN biz_region r ON r.name = c.region
SET c.region_code = r.code
WHERE c.region_code IS NULL;

-- 完整区划串（如“淮南市寿县”）：先按区县级匹配，避免同时命中省市名称
UPDATE biz_project p
JOIN biz_region r ON r.level = 3 AND p.region LIKE CONCAT('%', r.name, '%')
SET p.region_code = r.code
WHERE p.region_code IS NULL;

UPDATE biz_project_candidate c
JOIN biz_region r ON r.level = 3 AND c.region LIKE CONCAT('%', r.name, '%')
SET c.region_code = r.code
WHERE c.region_code IS NULL;

UPDATE biz_project p
JOIN biz_region r ON r.level = 2 AND p.region LIKE CONCAT('%', r.name, '%')
SET p.region_code = r.code
WHERE p.region_code IS NULL;

UPDATE biz_project_candidate c
JOIN biz_region r ON r.level = 2 AND c.region LIKE CONCAT('%', r.name, '%')
SET c.region_code = r.code
WHERE c.region_code IS NULL;

-- “省本级/市本级”等口径及历史名称无法匹配时，用项目编码前 4 位推导地市编码
UPDATE biz_project
SET region_code = CASE
    WHEN region = '省本级' THEN '340000'
    WHEN project_code REGEXP '^[0-9]{6}' THEN CONCAT(LEFT(project_code, 4), '00')
    ELSE region_code
END
WHERE region_code IS NULL
  AND (region = '省本级' OR project_code REGEXP '^[0-9]{6}')
  AND EXISTS (SELECT 1 FROM biz_region r WHERE r.code = CONCAT(LEFT(project_code, 4), '00'));

UPDATE biz_project_candidate
SET region_code = CASE
    WHEN region = '省本级' THEN '340000'
    WHEN project_code REGEXP '^[0-9]{6}' THEN CONCAT(LEFT(project_code, 4), '00')
    ELSE region_code
END
WHERE region_code IS NULL
  AND (region = '省本级' OR project_code REGEXP '^[0-9]{6}')
  AND EXISTS (SELECT 1 FROM biz_region r WHERE r.code = CONCAT(LEFT(project_code, 4), '00'));
