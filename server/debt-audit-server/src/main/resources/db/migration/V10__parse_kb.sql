-- ============================================================
-- V10 文档解析与知识库
-- 1. 解析任务与解析日志（状态机 / 页数耗时 / 失败重试）
-- 2. 知识库：库 / 文档 / 片段（向量化与检索演示）
-- 3. 菜单与按钮权限
-- 全部采用可重复执行写法
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_parse_task (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    project_id    BIGINT                DEFAULT NULL COMMENT '项目ID',
    project_name  VARCHAR(200)          DEFAULT NULL COMMENT '项目名称',
    file_name     VARCHAR(200) NOT NULL COMMENT '材料文件名',
    file_type     VARCHAR(20)           DEFAULT NULL COMMENT 'PDF/DOCX/XLSX/IMAGE/OFD',
    parse_route   VARCHAR(30)           DEFAULT NULL COMMENT 'TEXT_LAYER/OCR/DOCX/XLSX/IMAGE/OFD',
    status        VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/PARSING/SUCCESS/FAILED',
    page_count    INT          NOT NULL DEFAULT 0 COMMENT '页数',
    table_count   INT          NOT NULL DEFAULT 0 COMMENT '表格数',
    stamp_count   INT          NOT NULL DEFAULT 0 COMMENT '印章检测数',
    text_length   INT          NOT NULL DEFAULT 0 COMMENT '文本长度',
    confidence    DECIMAL(5, 4)         DEFAULT NULL COMMENT 'OCR/版面置信度',
    elapsed_ms    INT          NOT NULL DEFAULT 0 COMMENT '耗时（毫秒）',
    retry_count   INT          NOT NULL DEFAULT 0 COMMENT '重试次数',
    fail_reason   VARCHAR(300)          DEFAULT NULL COMMENT '失败原因',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finish_time   DATETIME              DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_parse_status (status),
    KEY idx_parse_project (project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '文档解析任务';

CREATE TABLE IF NOT EXISTS biz_parse_log (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    parse_task_id BIGINT       NOT NULL,
    level         VARCHAR(10)  NOT NULL DEFAULT 'INFO' COMMENT 'INFO/OK/WARN/ERROR',
    content       VARCHAR(500) NOT NULL,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_parse_log_task (parse_task_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '文档解析日志';

CREATE TABLE IF NOT EXISTS biz_kb_lib (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(120) NOT NULL,
    parent_id   BIGINT       NOT NULL DEFAULT 0,
    type        VARCHAR(20)           DEFAULT NULL COMMENT '制度/标准/项目/案例',
    description VARCHAR(300)          DEFAULT NULL,
    status      VARCHAR(20)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED/DISABLED',
    file_count  INT          NOT NULL DEFAULT 0,
    chunk_count INT          NOT NULL DEFAULT 0,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_kb_lib_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '知识库';

CREATE TABLE IF NOT EXISTS biz_kb_doc (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    lib_id      BIGINT       NOT NULL,
    doc_name    VARCHAR(200) NOT NULL,
    file_type   VARCHAR(20)           DEFAULT NULL,
    file_size   VARCHAR(30)           DEFAULT NULL,
    page_count  INT          NOT NULL DEFAULT 0,
    chunk_count INT          NOT NULL DEFAULT 0,
    status      VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/INDEXED/FAILED',
    source_type VARCHAR(20)  NOT NULL DEFAULT 'UPLOAD' COMMENT 'UPLOAD/PARSE/CASE',
    uploader    VARCHAR(64)           DEFAULT NULL,
    fail_reason VARCHAR(300)          DEFAULT NULL,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    index_time  DATETIME              DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_kb_doc_lib (lib_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '知识库文档';

CREATE TABLE IF NOT EXISTS biz_kb_chunk (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    doc_id     BIGINT      NOT NULL,
    lib_id     BIGINT      NOT NULL,
    chunk_no   INT         NOT NULL DEFAULT 1,
    page_no    INT                  DEFAULT NULL,
    section    VARCHAR(120)         DEFAULT NULL,
    content    TEXT        NOT NULL,
    create_time DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_kb_chunk_doc (doc_id),
    KEY idx_kb_chunk_lib (lib_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '知识库片段';

-- ============================================================
-- 菜单与权限
-- ============================================================
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(60, 0, '知识库管理', 'M', '/kb-root', NULL, NULL, 'Folder', 27, 1, 1),
(61, 60, '债务知识库维护', 'C', '/kb', 'kb/index', 'kb:list', NULL, 1, 1, 1),
(62, 60, '文档解析', 'C', '/parse', 'parse/index', 'parse:list', NULL, 2, 1, 1),
(6101, 61, '上传文件', 'B', NULL, NULL, 'kb:upload', NULL, 1, 0, 1),
(6102, 61, '重建索引', 'B', NULL, NULL, 'kb:index', NULL, 2, 0, 1),
(6103, 61, '删除文件', 'B', NULL, NULL, 'kb:delete', NULL, 3, 0, 1),
(6104, 61, '新建知识库', 'B', NULL, NULL, 'kb:create', NULL, 4, 0, 1),
(6201, 62, '提交解析', 'B', NULL, NULL, 'parse:create', NULL, 1, 0, 1),
(6202, 62, '执行解析', 'B', NULL, NULL, 'parse:execute', NULL, 2, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 60), (1, 61), (1, 62), (1, 6101), (1, 6102), (1, 6103), (1, 6104), (1, 6201), (1, 6202),
(4, 60), (4, 61), (4, 62), (4, 6101), (4, 6102), (4, 6103), (4, 6104), (4, 6201), (4, 6202);

-- ============================================================
-- 演示数据：知识库
-- ============================================================
INSERT INTO biz_kb_lib (name, parent_id, type, description, status, file_count, chunk_count)
SELECT '专项债券政策法规库', 0, '制度', '专项债券管理办法、监管政策与操作指引', 'ENABLED', 186, 8420 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_kb_lib WHERE name = '专项债券政策法规库');
INSERT INTO biz_kb_lib (name, parent_id, type, description, status, file_count, chunk_count)
SELECT '财政评审标准库', 0, '标准', '财政评审口径、收益测算与覆盖倍数标准', 'ENABLED', 74, 3260 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_kb_lib WHERE name = '财政评审标准库');
INSERT INTO biz_kb_lib (name, parent_id, type, description, status, file_count, chunk_count)
SELECT '项目知识库', 0, '项目', '项目申报材料解析后的结构化片段', 'ENABLED', 51, 6600 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_kb_lib WHERE name = '项目知识库');
INSERT INTO biz_kb_lib (name, parent_id, type, description, status, file_count, chunk_count)
SELECT '典型案例库', 0, '案例', '已归档典型案例，供 AI 研判参考', 'ENABLED', 12, 480 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM biz_kb_lib WHERE name = '典型案例库');

-- 知识库文档
INSERT INTO biz_kb_doc (lib_id, doc_name, file_type, file_size, page_count, chunk_count, status, source_type, uploader, fail_reason, index_time)
SELECT l.id, d.doc_name, d.file_type, d.file_size, d.page_count, d.chunk_count, d.status, d.source_type, '张伟', d.fail_reason, d.index_time
FROM biz_kb_lib l
JOIN (
    SELECT '专项债券政策法规库' AS lib_name, '地方政府专项债券资金管理办法.pdf' AS doc_name, 'PDF' AS file_type, '2.4 MB' AS file_size, 46 AS page_count, 318 AS chunk_count, 'INDEXED' AS status, 'UPLOAD' AS source_type, NULL AS fail_reason, '2026-11-10 08:01:00' AS index_time
    UNION ALL SELECT '专项债券政策法规库', '专项债券项目穿透式监测工作方案.pdf', 'PDF', '1.1 MB', 22, 156, 'INDEXED', 'UPLOAD', NULL, '2026-11-09 17:20:00'
    UNION ALL SELECT '财政评审标准库', '专项债券项目财务评估报告编制指引.pdf', 'PDF', '1.8 MB', 35, 268, 'INDEXED', 'UPLOAD', NULL, '2026-11-10 17:22:00'
    UNION ALL SELECT '财政评审标准库', '项目收益与融资自求平衡测算口径.docx', 'DOCX', '0.6 MB', 18, 132, 'INDEXED', 'UPLOAD', NULL, '2026-11-08 11:05:00'
    UNION ALL SELECT '项目知识库', '城东产业园区基础设施建设项目实施方案.pdf', 'PDF', '2.8 MB', 42, 318, 'INDEXED', 'PARSE', NULL, '2026-11-12 15:22:00'
    UNION ALL SELECT '项目知识库', '城东产业园区基础设施项目财务评估报告.pdf', 'PDF', '1.5 MB', 31, 226, 'INDEXED', 'PARSE', NULL, '2026-11-12 15:22:00'
    UNION ALL SELECT '项目知识库', '用地预审意见（扫描件）.pdf', 'PDF', '3.2 MB', 6, 0, 'FAILED', 'PARSE', '第 3-4 页图像损坏，OCR 识别失败', NULL
    UNION ALL SELECT '典型案例库', '滨江物流枢纽基础设施项目审核案例.pdf', 'PDF', '4.1 MB', 28, 214, 'PENDING', 'CASE', NULL, NULL
) d ON d.lib_name = l.name
WHERE NOT EXISTS (SELECT 1 FROM biz_kb_doc x WHERE x.lib_id = l.id AND x.doc_name = d.doc_name);

-- 知识库片段（检索命中演示）
INSERT INTO biz_kb_chunk (doc_id, lib_id, chunk_no, page_no, section, content)
SELECT d.id, d.lib_id, c.chunk_no, c.page_no, c.section, c.content
FROM biz_kb_doc d
JOIN (
    SELECT '地方政府专项债券资金管理办法.pdf' AS doc_name, 1 AS chunk_no, 5 AS page_no, '第三章 资金使用' AS section,
           '专项债券资金应当用于有一定收益的公益性项目，不得用于经常性支出、发放工资、单位运行经费和支付各种罚款、利息等。' AS content
    UNION ALL SELECT '地方政府专项债券资金管理办法.pdf', 2, 8, '第四章 偿还机制', '项目单位应当落实偿债资金来源，项目收益无法覆盖本息的，由本级政府统筹安排资金偿还，不得通过新一轮债券置换。'
    UNION ALL SELECT '地方政府专项债券资金管理办法.pdf', 3, 12, '第五章 监督管理', '对专项债券项目实行穿透式监测，重点监测项目开工建设、资金使用、运营收益和偿债能力等情况。'
    UNION ALL SELECT '专项债券项目穿透式监测工作方案.pdf', 1, 3, '二、监测内容', '监测项目前期手续办理情况，重点核查立项、用地、规划、施工许可等手续是否齐全有效。'
    UNION ALL SELECT '专项债券项目财务评估报告编制指引.pdf', 1, 6, '三、收益测算', '项目收益测算应当遵循谨慎性原则，收入单价不得明显高于同区域同类项目平均水平，运营成本应当完整计入。'
    UNION ALL SELECT '专项债券项目财务评估报告编制指引.pdf', 2, 9, '四、覆盖倍数', '专项债券项目本息覆盖倍数原则上不低于 1.2 倍，低于参考线的应当补充说明并提示风险。'
    UNION ALL SELECT '项目收益与融资自求平衡测算口径.docx', 1, 2, '一、测算范围', '项目收益应当覆盖债券本息，测算期应当与债券期限匹配，不得通过财政补贴虚增项目收益。'
    UNION ALL SELECT '城东产业园区基础设施建设项目实施方案.pdf', 1, 7, '第二章 建设内容', '本项目总建筑面积 12.6 万平方米，主要建设标准厂房、研发中心及配套停车位，总投资 45,300 万元。'
    UNION ALL SELECT '城东产业园区基础设施建设项目实施方案.pdf', 2, 18, '第五章 收益测算', '项目建成后厂房租金按 28 元/平方米·月测算，年租金收入 3,120 万元，园区服务费 480 万元，停车位收入 160 万元。'
    UNION ALL SELECT '城东产业园区基础设施项目财务评估报告.pdf', 1, 7, '四、覆盖倍数', '经测算，项目本息覆盖倍数为 1.26，高于监管参考线 1.2，项目收益可以覆盖债券本息。'
    UNION ALL SELECT '滨江物流枢纽基础设施项目审核案例.pdf', 1, 4, '案例摘要', '该项目因可行性研究报告缺少运营成本测算，AI 给出依据不足结论，人工复核后补充材料并通过。'
    UNION ALL SELECT '滨江物流枢纽基础设施项目审核案例.pdf', 2, 11, '经验总结', '项目收入测算应提供区域同类项目价格对比依据，避免单价偏高导致覆盖倍数虚高。'
) c ON c.doc_name = d.doc_name
WHERE NOT EXISTS (SELECT 1 FROM biz_kb_chunk k WHERE k.doc_id = d.id AND k.chunk_no = c.chunk_no);

-- ============================================================
-- 演示数据：文档解析任务与日志
-- ============================================================
INSERT INTO biz_parse_task (project_id, project_name, file_name, file_type, parse_route, status, page_count, table_count, stamp_count, text_length, confidence, elapsed_ms, retry_count, fail_reason, create_time, finish_time)
SELECT p.id, p.project_name, d.file_name, d.file_type, d.parse_route, d.status, d.page_count, d.table_count, d.stamp_count,
       d.text_length, d.confidence, d.elapsed_ms, d.retry_count, d.fail_reason, d.create_time, d.finish_time
FROM biz_project p
JOIN (
    SELECT '3401002026001' AS code, '项目实施方案.pdf' AS file_name, 'PDF' AS file_type, 'TEXT_LAYER' AS parse_route, 'SUCCESS' AS status, 42 AS page_count, 8 AS table_count, 0 AS stamp_count, 58620 AS text_length, 0.9900 AS confidence, 18400 AS elapsed_ms, 0 AS retry_count, NULL AS fail_reason, '2026-11-12 14:02:00' AS create_time, '2026-11-12 14:02:18' AS finish_time
    UNION ALL SELECT '3401002026001', '财务评估报告.pdf', 'PDF', 'TEXT_LAYER', 'SUCCESS', 31, 26, 1, 39240, 0.9800, 22100, 0, NULL, '2026-11-12 14:02:20', '2026-11-12 14:02:42'
    UNION ALL SELECT '3401002026001', '法律意见书.pdf', 'PDF', 'OCR', 'SUCCESS', 9, 0, 3, 12680, 0.9300, 31200, 1, NULL, '2026-11-12 14:03:00', '2026-11-12 14:03:31'
    UNION ALL SELECT '3401002026001', '项目信息表.xlsx', 'XLSX', 'XLSX', 'SUCCESS', 4, 4, 0, 8420, 0.9900, 2600, 0, NULL, '2026-11-12 14:03:40', '2026-11-12 14:03:43'
    UNION ALL SELECT '3401002026002', '项目实施方案.pdf', 'PDF', 'TEXT_LAYER', 'SUCCESS', 36, 6, 0, 46200, 0.9800, 16800, 0, NULL, '2026-11-12 14:05:00', '2026-11-12 14:05:17'
    UNION ALL SELECT '3401002026002', '用地预审意见（扫描件）.pdf', 'PDF', 'OCR', 'FAILED', 6, 0, 1, 0, 0.4100, 9000, 1, '第 3-4 页图像损坏，OCR 识别失败', '2026-11-12 14:05:20', '2026-11-12 14:05:29'
    UNION ALL SELECT '3401002026003', '项目实施方案.pdf', 'PDF', 'TEXT_LAYER', 'SUCCESS', 56, 12, 0, 72400, 0.9800, 27600, 0, NULL, '2026-11-12 14:08:00', '2026-11-12 14:08:28'
    UNION ALL SELECT '3401002026003', '环评批复.pdf', 'PDF', 'OCR', 'PARSING', 12, 0, 1, 0, NULL, 0, 0, NULL, '2026-11-12 14:09:00', NULL
    UNION ALL SELECT '3401002026003', '项目信息表.xlsx', 'XLSX', 'XLSX', 'PENDING', 0, 0, 0, 0, NULL, 0, 0, NULL, '2026-11-12 14:09:30', NULL
) d ON d.code = p.project_code
WHERE NOT EXISTS (
    SELECT 1 FROM biz_parse_task t WHERE t.project_id = p.id AND t.file_name = d.file_name
);

INSERT INTO biz_parse_log (parse_task_id, level, content, create_time)
SELECT t.id, d.level, d.content, d.create_time
FROM biz_parse_task t
JOIN (
    SELECT '3401002026001' AS code, '项目实施方案.pdf' AS file_name, 'INFO' AS level, '开始解析，路由 PDF 文本层，共 42 页' AS content, '2026-11-12 14:02:00' AS create_time
    UNION ALL SELECT '3401002026001', '项目实施方案.pdf', 'OK', '版面解析完成：标题 4 级、段落 286 个、表格 8 张', '2026-11-12 14:02:12'
    UNION ALL SELECT '3401002026001', '项目实施方案.pdf', 'OK', '解析完成：文本块 318 个，已生成知识库片段', '2026-11-12 14:02:18'
    UNION ALL SELECT '3401002026001', '法律意见书.pdf', 'WARN', '扫描件置信度 0.93，第 6 页存在轻微倾斜，已自动校正', '2026-11-12 14:03:10'
    UNION ALL SELECT '3401002026001', '法律意见书.pdf', 'OK', '印章检测完成：检测到印章 3 处，章内单位名称匹配通过', '2026-11-12 14:03:28'
    UNION ALL SELECT '3401002026002', '用地预审意见（扫描件）.pdf', 'ERROR', '第 3-4 页图像损坏，OCR 识别失败', '2026-11-12 14:05:29'
    UNION ALL SELECT '3401002026002', '用地预审意见（扫描件）.pdf', 'INFO', '已转入失败队列，可点击重试解析', '2026-11-12 14:05:29'
    UNION ALL SELECT '3401002026003', '环评批复.pdf', 'INFO', '开始解析，路由扫描件 OCR，共 12 页', '2026-11-12 14:09:00'
    UNION ALL SELECT '3401002026003', '环评批复.pdf', 'INFO', 'OCR 识别进行中：已完成 7/12 页，平均置信度 0.91', '2026-11-12 14:09:20'
) d ON d.code = t.project_id AND d.file_name = t.file_name
WHERE NOT EXISTS (
    SELECT 1 FROM biz_parse_log l WHERE l.parse_task_id = t.id AND l.content = d.content
);
