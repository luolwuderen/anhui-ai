-- ============================================================
-- V72 知识库创建字段（对齐原型）：所属区划 + 切片策略
-- 1) region_codes：所属区划，多个用逗号分隔，允许为空
-- 2) slice_strategy：PARAGRAPH 按段落 / HEADING 按章节标题 / FIXED 固定长度；
--    NULL 表示沿用全局切片策略，存量知识库行为不变
-- 可重复执行：按 information_schema 判断后再执行 DDL
-- ============================================================

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_kb_lib ADD COLUMN region_codes VARCHAR(200) NULL COMMENT ''所属区划，多个用逗号分隔''',
    'SELECT 1') FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'biz_kb_lib' AND column_name = 'region_codes');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_kb_lib ADD COLUMN slice_strategy VARCHAR(20) NULL COMMENT ''切片策略：PARAGRAPH 按段落 / HEADING 按章节标题 / FIXED 固定长度，NULL 沿用全局''',
    'SELECT 1') FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'biz_kb_lib' AND column_name = 'slice_strategy');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
