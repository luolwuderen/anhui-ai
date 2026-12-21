-- ============================================================
-- V73 知识库自定义切片
-- 1) slice_strategy 扩展支持内置预设与 CUSTOM
-- 2) 新增 slice_config：CUSTOM 时保存自定义参数 JSON
--    {"chunkSize":512,"overlap":64,"sectionMax":40,"tableMax":1200,"headingDetect":true}
-- 可重复执行：按 information_schema 判断后再执行 DDL
-- ============================================================

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_kb_lib ADD COLUMN slice_config VARCHAR(500) NULL COMMENT ''自定义切片参数 JSON，仅 slice_strategy=CUSTOM 时使用''',
    'SELECT 1') FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'biz_kb_lib' AND column_name = 'slice_config');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
