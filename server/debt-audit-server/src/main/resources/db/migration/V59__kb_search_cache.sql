-- ============================================================
-- V59 缓存与批量合并优化（T11-05）
-- 1. 知识库检索结果二级缓存表：进程内 L1 + 数据库 L2 持久复用
-- 2. 缓存参数落 sys_param（category=AI），系统参数页可改、运行时即时生效
-- 说明：脚本可重复执行；只缓存检索结果，不缓存模型输出
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_kb_search_cache (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    cache_key     CHAR(64)     NOT NULL COMMENT '缓存键：SHA-256(知识库|TopK|向量模型|规范化查询)',
    lib_id        BIGINT                DEFAULT NULL COMMENT '知识库ID，为空表示跨库检索',
    top_k         INT          NOT NULL DEFAULT 5 COMMENT '召回条数',
    query_text    VARCHAR(500) NOT NULL COMMENT '原始检索词，仅用于展示',
    method        VARCHAR(16)  NOT NULL DEFAULT 'KEYWORD' COMMENT 'HYBRID/KEYWORD',
    embed_model   VARCHAR(64)           DEFAULT NULL COMMENT '查询向量模型，未接入时为空',
    result_json   MEDIUMTEXT   NOT NULL COMMENT '检索结果快照（KbSearchResultVO 列表）',
    hit_count     INT          NOT NULL DEFAULT 0 COMMENT 'L2 命中次数',
    create_time   DATETIME     NOT NULL COMMENT '写入时间',
    last_hit_time DATETIME              DEFAULT NULL COMMENT '最近命中时间',
    expire_time   DATETIME     NOT NULL COMMENT '过期时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_kb_search_cache_key (cache_key),
    KEY idx_kb_search_cache_lib (lib_id),
    KEY idx_kb_search_cache_expire (expire_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '知识库检索结果缓存（T11-05）';

INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('ai.cache.search_enabled', '启用检索缓存', 'true', 'true', 'SWITCH', 'AI', '开启后知识库检索结果进入两级缓存，索引变更自动失效'),
('ai.cache.l1_ttl_seconds', '检索缓存 L1 有效期（秒）', '60', '60', 'NUMBER', 'AI', '进程内缓存有效期，取值 5—600'),
('ai.cache.l2_ttl_seconds', '检索缓存 L2 有效期（秒）', '600', '600', 'NUMBER', 'AI', '数据库缓存有效期，取值 30—86400'),
('ai.cache.max_entries', '检索缓存 L1 最大条目', '500', '500', 'NUMBER', 'AI', '进程内缓存条目上限，取值 50—5000');
