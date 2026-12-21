-- ============================================================
-- V66 知识库项目级权限隔离
-- 1) biz_kb_lib 增加归属范围（GLOBAL 全局 / PROJECT 项目）与所属项目
-- 2) 新增项目成员表，作为「业务人员自己的项目」的唯一数据来源
-- 3) 新增项目成员维护权限
-- 存量知识库统一保持 GLOBAL，避免上线后原有文档突然不可见
-- ============================================================

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_kb_lib ADD COLUMN scope VARCHAR(16) NOT NULL DEFAULT ''GLOBAL'' COMMENT ''归属范围：GLOBAL 全局 / PROJECT 项目''',
    'SELECT 1') FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'biz_kb_lib' AND column_name = 'scope');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_kb_lib ADD COLUMN project_id BIGINT NULL COMMENT ''所属项目，scope=PROJECT 时必填''',
    'SELECT 1') FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'biz_kb_lib' AND column_name = 'project_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE biz_kb_lib ADD KEY idx_kb_lib_project (project_id)',
    'SELECT 1') FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'biz_kb_lib' AND index_name = 'idx_kb_lib_project');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE biz_kb_lib SET scope = 'GLOBAL' WHERE scope IS NULL OR scope = '';

CREATE TABLE IF NOT EXISTS biz_project_member (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL COMMENT '项目 ID',
    user_id BIGINT NOT NULL COMMENT '成员用户 ID',
    member_role VARCHAR(16) NOT NULL DEFAULT 'HANDLER' COMMENT 'OWNER 负责人 / HANDLER 经办人',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    tenant_id BIGINT NOT NULL DEFAULT 1,
    UNIQUE KEY uk_project_member (tenant_id, project_id, user_id),
    KEY idx_project_member_user (tenant_id, user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '项目成员，决定业务人员可见的项目与项目知识库';

-- 项目成员维护权限（查看与保存共用）
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(1107, 11, '维护项目成员', 'B', NULL, NULL, 'project:member', NULL, 7, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 1107), (4, 1107);
