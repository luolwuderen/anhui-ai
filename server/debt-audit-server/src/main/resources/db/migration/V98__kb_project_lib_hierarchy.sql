-- ============================================================
-- V98：项目知识库统一归入「项目知识库」分组
-- 说明：
--   1. 「项目知识库」是 V10 初始化的全局分组库（按租户唯一名称）。
--   2. 为每个租户补齐该分组（已存在时由 uk_kb_lib_name 忽略）。
--   3. 将 scope=PROJECT 的项目库幂等挂到同租户分组库下，修复历史 parent_id=0。
-- ============================================================

-- 分组根本身保持顶级、全局库属性，避免被历史编辑改成子库或项目库
UPDATE biz_kb_lib
SET parent_id = 0,
    scope = 'GLOBAL',
    project_id = NULL
WHERE name = '项目知识库'
  AND type = '项目'
  AND (parent_id <> 0 OR scope <> 'GLOBAL' OR project_id IS NOT NULL);

-- 为已有租户补齐「项目知识库」分组（INSERT IGNORE 依赖 tenant_id+name 唯一键）
INSERT IGNORE INTO biz_kb_lib
    (name, parent_id, type, description, status, scope, project_id,
     file_count, chunk_count, tenant_id, create_time, update_time)
SELECT '项目知识库', 0, '项目', '项目申报材料解析后的结构化片段与各项目知识库分组',
       'ENABLED', 'GLOBAL', NULL, 0, 0, t.id, NOW(), NOW()
FROM sys_tenant t;

-- 存量项目库统一挂到同租户分组下
UPDATE biz_kb_lib p
JOIN biz_kb_lib r
  ON r.tenant_id = p.tenant_id
 AND r.name = '项目知识库'
SET p.parent_id = r.id,
    p.update_time = NOW()
WHERE p.scope = 'PROJECT'
  AND p.parent_id <> r.id;
