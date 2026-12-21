-- ============================================================
-- V74 系统管理按原型调整：菜单顺序、用户授权管理、角色授权管理、版本发布与备份
-- 说明：
--   1) 系统管理子项顺序与原型一致（用户管理保留原名，不做改名）；
--   2) 恢复 V33 隐藏的「用户授权」菜单，更名为「用户授权管理」，并新增
--      「角色授权管理」「版本发布与备份」两个页面菜单与按钮权限点；
--   3) 新增版本发布记录表、数据备份记录表；
--   4) 角色表补充敏感字段脱敏标记（供数据脱敏策略读取）；
-- 幂等：菜单/授权使用 INSERT IGNORE，排序与启停为幂等 UPDATE，
--       建表使用 CREATE TABLE IF NOT EXISTS，加列使用 information_schema 判断。
-- ============================================================

-- 1. 用户授权菜单恢复并改名（原 V33 隐藏）
UPDATE sys_menu
SET name      = '用户授权管理',
    sort      = 4,
    visible   = 1,
    status    = 1,
    perm      = 'system:grant:list',
    path      = '/system/grant',
    component = 'system/grant'
WHERE id = 54;

-- 2. 新增页面菜单与按钮权限点
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(5030, 50, '角色授权管理', 'C', '/system/auth', 'system/auth', 'system:auth:list', NULL, 5, 1, 1),
(5040, 50, '版本发布与备份', 'C', '/system/release', 'system/release', 'system:release:list', NULL, 9, 1, 1),
(5411, 54, '授予角色', 'B', NULL, NULL, 'system:grant:save', NULL, 1, 0, 1),
(5412, 54, '回收授权', 'B', NULL, NULL, 'system:grant:revoke', NULL, 2, 0, 1),
(5031, 5030, '保存角色授权', 'B', NULL, NULL, 'system:auth:save', NULL, 1, 0, 1),
(5041, 5040, '发起发布', 'B', NULL, NULL, 'system:release:publish', NULL, 1, 0, 1),
(5042, 5040, '回滚版本', 'B', NULL, NULL, 'system:release:rollback', NULL, 2, 0, 1),
(5043, 5040, '立即备份', 'B', NULL, NULL, 'system:release:backup', NULL, 3, 0, 1),
(5044, 5040, '恢复备份', 'B', NULL, NULL, 'system:release:restore', NULL, 4, 0, 1);

-- 3. 系统管理子项排序与原型对齐
--    用户管理 1 / 菜单管理 2 / 角色管理 3 / 用户授权管理 4 / 角色授权管理 5 /
--    安全策略 6 / 数据字典 7 / 参数配置 8 / 版本发布与备份 9 / 操作日志 10 /
--    登录日志 11 / 租户管理 12 / 开放应用 13 / 审计工作台 14
UPDATE sys_menu
SET sort = CASE id
               WHEN 51 THEN 1
               WHEN 53 THEN 2
               WHEN 52 THEN 3
               WHEN 54 THEN 4
               WHEN 5030 THEN 5
               WHEN 55 THEN 6
               WHEN 56 THEN 7
               WHEN 57 THEN 8
               WHEN 5040 THEN 9
               WHEN 58 THEN 10
               WHEN 59 THEN 11
               WHEN 5010 THEN 12
               WHEN 5020 THEN 13
               WHEN 5810 THEN 14
    END
WHERE id IN (51, 52, 53, 54, 55, 56, 57, 58, 59, 5010, 5020, 5030, 5040, 5810);

-- 4. 系统管理员（角色 1）获得新增页面与按钮授权
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 54), (1, 5411), (1, 5412),
(1, 5030), (1, 5031),
(1, 5040), (1, 5041), (1, 5042), (1, 5043), (1, 5044);

-- 5. 版本发布记录
CREATE TABLE IF NOT EXISTS sys_release_record
(
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    version       VARCHAR(50)  NOT NULL COMMENT '版本号',
    env           VARCHAR(20)  NOT NULL DEFAULT '生产' COMMENT '目标环境',
    publisher     VARCHAR(50)           DEFAULT NULL COMMENT '发布人',
    content       VARCHAR(1000)         DEFAULT NULL COMMENT '变更内容',
    status        VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING 待复核 SUCCESS 成功 FAILED 失败',
    rollback_from VARCHAR(50)           DEFAULT NULL COMMENT '回滚来源版本',
    publish_time  DATETIME              DEFAULT NULL COMMENT '发布时间',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_release_create (create_time),
    KEY idx_release_version (version)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT '版本发布记录';

-- 6. 数据备份记录
CREATE TABLE IF NOT EXISTS sys_backup_record
(
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    backup_time DATETIME    NOT NULL COMMENT '备份时间',
    type        VARCHAR(20) NOT NULL DEFAULT '全量' COMMENT '备份类型',
    size        VARCHAR(20)          DEFAULT NULL COMMENT '备份大小',
    duration    VARCHAR(20)          DEFAULT NULL COMMENT '耗时',
    status      VARCHAR(20) NOT NULL DEFAULT 'RUNNING' COMMENT 'RUNNING 进行中 SUCCESS 成功 FAILED 失败',
    location    VARCHAR(100)         DEFAULT NULL COMMENT '存储位置',
    operator    VARCHAR(50)          DEFAULT NULL COMMENT '操作人',
    remark      VARCHAR(255)         DEFAULT NULL COMMENT '说明',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_backup_time (backup_time)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT '数据备份记录';

-- 7. 角色敏感字段脱敏标记（供数据脱敏策略读取）
SET @ddl := (SELECT IF(COUNT(*) = 0,
                       'ALTER TABLE sys_role ADD COLUMN mask_project_amount TINYINT NOT NULL DEFAULT 0 COMMENT ''项目金额脱敏标记'' AFTER remark',
                       'SELECT 1')
             FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE()
               AND TABLE_NAME = 'sys_role'
               AND COLUMN_NAME = 'mask_project_amount');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(COUNT(*) = 0,
                       'ALTER TABLE sys_role ADD COLUMN mask_phone TINYINT NOT NULL DEFAULT 0 COMMENT ''联系人手机号脱敏标记'' AFTER mask_project_amount',
                       'SELECT 1')
             FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE()
               AND TABLE_NAME = 'sys_role'
               AND COLUMN_NAME = 'mask_phone');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 8. 基线记录：系统初始化版本与基线备份（仅在空表时写入一次）
INSERT INTO sys_release_record (version, env, publisher, content, status, publish_time)
SELECT 'V1.0.0', '生产', '系统初始化', '首个正式版本上线', 'SUCCESS', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_release_record);

INSERT INTO sys_backup_record (backup_time, type, size, duration, status, location, operator, remark)
SELECT NOW(), '全量', '—', '—', 'SUCCESS', '政务云内网 + 异地灾备', '系统初始化', '基线备份记录'
WHERE NOT EXISTS (SELECT 1 FROM sys_backup_record);
