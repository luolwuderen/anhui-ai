-- ============================================================
-- V30 知识库向量化与混合检索（T04-12 / T04-13）
-- 片段表补充向量列与向量模型标识；文档表补充索引方式标记。
-- 全部采用可重复执行写法（information_schema 判断列是否存在）。
-- ============================================================

-- 1. 片段向量：JSON 数组字符串（bge-small-zh 768 维），未配置向量服务时为空
SET @add_embedding := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_kb_chunk ADD COLUMN embedding LONGTEXT DEFAULT NULL COMMENT ''片段向量（JSON 数组）'' AFTER content',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_chunk' AND COLUMN_NAME = 'embedding'
);
PREPARE stmt_embedding FROM @add_embedding;
EXECUTE stmt_embedding;
DEALLOCATE PREPARE stmt_embedding;

-- 2. 向量模型标识：用于校验向量维度与来源，便于模型切换后重建
SET @add_embed_model := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_kb_chunk ADD COLUMN embed_model VARCHAR(64) DEFAULT NULL COMMENT ''向量模型标识'' AFTER embedding',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_chunk' AND COLUMN_NAME = 'embed_model'
);
PREPARE stmt_embed_model FROM @add_embed_model;
EXECUTE stmt_embed_model;
DEALLOCATE PREPARE stmt_embed_model;

-- 3. 文档索引方式：VECTOR 已向量化 / KEYWORD 仅关键词（未接入向量服务）
SET @add_index_method := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_kb_doc ADD COLUMN index_method VARCHAR(16) DEFAULT NULL COMMENT ''VECTOR/KEYWORD'' AFTER chunk_count',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_kb_doc' AND COLUMN_NAME = 'index_method'
);
PREPARE stmt_index_method FROM @add_index_method;
EXECUTE stmt_index_method;
DEALLOCATE PREPARE stmt_index_method;
