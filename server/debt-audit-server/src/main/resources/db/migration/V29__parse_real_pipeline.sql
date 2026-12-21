-- ============================================================
-- V29 文档解析真实化（T04-03/04/05/06/07）
-- 解析任务补充：文件访问地址、解析方式标记、结构化结果 JSON。
-- 全部采用可重复执行写法（information_schema 判断列是否存在）。
-- ============================================================

-- 1. 文件访问地址：真实解析时由调用方传入（上传/存储管道作为后续任务）
SET @add_file_url := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_parse_task ADD COLUMN file_url VARCHAR(500) DEFAULT NULL COMMENT ''文件访问地址（真实解析时传入）'' AFTER file_type',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_parse_task' AND COLUMN_NAME = 'file_url'
);
PREPARE stmt_file_url FROM @add_file_url;
EXECUTE stmt_file_url;
DEALLOCATE PREPARE stmt_file_url;

-- 2. 解析方式：REAL 真实解析服务 / LOCAL_FALLBACK 本地兜底（标注非真实）
SET @add_parse_method := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_parse_task ADD COLUMN parse_method VARCHAR(16) DEFAULT NULL COMMENT ''REAL/LOCAL_FALLBACK'' AFTER confidence',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_parse_task' AND COLUMN_NAME = 'parse_method'
);
PREPARE stmt_parse_method FROM @add_parse_method;
EXECUTE stmt_parse_method;
DEALLOCATE PREPARE stmt_parse_method;

-- 3. 结构化结果 JSON：版面块 / 表格 / 印章详情（供后续向量化与评审引用）
SET @add_result_json := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_parse_task ADD COLUMN result_json TEXT DEFAULT NULL COMMENT ''解析结构化结果 JSON'' AFTER parse_method',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_parse_task' AND COLUMN_NAME = 'result_json'
);
PREPARE stmt_result_json FROM @add_result_json;
EXECUTE stmt_result_json;
DEALLOCATE PREPARE stmt_result_json;
