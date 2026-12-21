-- ============================================================
-- V58 切片策略优化（T11-04）
-- 1. 片段表补充类型与字数：chunk_type（TEXT/TABLE）、char_count
-- 2. 文档表记录最近一次入库生效的切片参数：chunk_size、chunk_overlap
-- 3. 切片参数落 sys_param（category=AI），系统参数页可改、运行时即时生效
-- 全部采用可重复执行写法
-- ============================================================

-- 1. 片段类型：TEXT 正文 / TABLE 表格块
SET @add_chunk_type := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_kb_chunk ADD COLUMN chunk_type VARCHAR(16) NOT NULL DEFAULT ''TEXT'' COMMENT ''TEXT/TABLE'' AFTER section',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_chunk' AND COLUMN_NAME = 'chunk_type'
);
PREPARE stmt_chunk_type FROM @add_chunk_type;
EXECUTE stmt_chunk_type;
DEALLOCATE PREPARE stmt_chunk_type;

-- 2. 片段字数（按字符计，便于切片长度分布核对）
SET @add_char_count := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_kb_chunk ADD COLUMN char_count INT NOT NULL DEFAULT 0 COMMENT ''片段字数'' AFTER content',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_chunk' AND COLUMN_NAME = 'char_count'
);
PREPARE stmt_char_count FROM @add_char_count;
EXECUTE stmt_char_count;
DEALLOCATE PREPARE stmt_char_count;

-- 3. 文档记录最近一次入库生效的片段长度与重叠字符
SET @add_chunk_size := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_kb_doc ADD COLUMN chunk_size INT DEFAULT NULL COMMENT ''入库生效片段长度'' AFTER chunk_count',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_doc' AND COLUMN_NAME = 'chunk_size'
);
PREPARE stmt_chunk_size FROM @add_chunk_size;
EXECUTE stmt_chunk_size;
DEALLOCATE PREPARE stmt_chunk_size;

SET @add_chunk_overlap := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_kb_doc ADD COLUMN chunk_overlap INT DEFAULT NULL COMMENT ''入库生效重叠字符'' AFTER chunk_size',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_doc' AND COLUMN_NAME = 'chunk_overlap'
);
PREPARE stmt_chunk_overlap FROM @add_chunk_overlap;
EXECUTE stmt_chunk_overlap;
DEALLOCATE PREPARE stmt_chunk_overlap;

-- 4. 切片参数（AI 分类，系统参数页可运行时编辑；服务层越界夹取）
INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('ai.slice.chunk_size', '切片目标片段长度', '500', '500', 'NUMBER', 'AI', '单片段目标字符数，取值 200—2000，超出按边界夹取'),
('ai.slice.overlap', '切片重叠字符数', '80', '80', 'NUMBER', 'AI', '相邻片段重叠字符数，取值 0—片段长度一半，超出按边界夹取'),
('ai.slice.section_max', '章节标题显示长度', '40', '40', 'NUMBER', 'AI', '章节标题截断长度，取值 8—120'),
('ai.slice.table_max', '表格片段长度上限', '1200', '1200', 'NUMBER', 'AI', '表格块单片段字符上限，取值 200—4000，超出按行拆分并重复表头'),
('ai.slice.heading_detect', '按标题识别章节', 'true', 'true', 'SWITCH', 'AI', '开启后按「第X章/一、/（一）/1.」等标题切分章节，关闭则仅按长度切分');
