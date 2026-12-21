-- ============================================================
-- V31 知识库真实内容切片（T04-11）
-- 文档表补充原始文本与切片来源标记，供按真实内容切片与向量化。
-- 全部采用可重复执行写法（information_schema 判断列是否存在）。
-- ============================================================

-- 1. 原始文本：文本类文件上传时直接入库，或由文档解析服务/运维回填
SET @add_content_text := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_kb_doc ADD COLUMN content_text LONGTEXT DEFAULT NULL COMMENT ''原始文本（切片来源）'' AFTER chunk_count',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_doc' AND COLUMN_NAME = 'content_text'
);
PREPARE stmt_content_text FROM @add_content_text;
EXECUTE stmt_content_text;
DEALLOCATE PREPARE stmt_content_text;

-- 2. 切片来源：TEXT 真实文本 / TEMPLATE 无文本时的模板占位切片
SET @add_slice_source := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_kb_doc ADD COLUMN slice_source VARCHAR(16) DEFAULT NULL COMMENT ''TEXT/TEMPLATE'' AFTER index_method',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_doc' AND COLUMN_NAME = 'slice_source'
);
PREPARE stmt_slice_source FROM @add_slice_source;
EXECUTE stmt_slice_source;
DEALLOCATE PREPARE stmt_slice_source;
