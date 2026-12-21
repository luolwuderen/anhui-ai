-- ============================================================
-- V1 平台底座：组织、用户、角色、菜单、字典、参数、日志
-- ============================================================

CREATE TABLE sys_dept (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    parent_id   BIGINT       NOT NULL DEFAULT 0 COMMENT '上级部门',
    name        VARCHAR(100) NOT NULL COMMENT '部门名称',
    code        VARCHAR(50)  NOT NULL COMMENT '部门编码（项目归属匹配用，不可修改）',
    leader      VARCHAR(50)           DEFAULT NULL COMMENT '负责人',
    seal_url    VARCHAR(500)          DEFAULT NULL COMMENT '单位印章文件地址',
    data_scope  VARCHAR(20)  NOT NULL DEFAULT 'DEPT' COMMENT '数据范围：ALL/DEPT/DEPT_AND_CHILD/SELF',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1 启用 0 停用',
    sort        INT          NOT NULL DEFAULT 0 COMMENT '排序',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_dept_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '组织机构';

CREATE TABLE sys_user (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    username        VARCHAR(50)  NOT NULL COMMENT '登录账号',
    password        VARCHAR(100) NOT NULL COMMENT 'BCrypt 口令',
    real_name       VARCHAR(50)  NOT NULL COMMENT '姓名',
    dept_id         BIGINT                DEFAULT NULL COMMENT '所属部门',
    phone           VARCHAR(20)           DEFAULT NULL COMMENT '手机号',
    status          TINYINT      NOT NULL DEFAULT 9 COMMENT '1 启用 0 停用 2 冻结 9 待授权',
    protected_flag  TINYINT      NOT NULL DEFAULT 0 COMMENT '1 受保护（三员）',
    last_login_time DATETIME              DEFAULT NULL,
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_username (username),
    KEY idx_user_dept (dept_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '用户账号';

CREATE TABLE sys_role (
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    code           VARCHAR(50) NOT NULL COMMENT '角色编码',
    name           VARCHAR(50) NOT NULL COMMENT '角色名称',
    data_scope     VARCHAR(20) NOT NULL DEFAULT 'DEPT' COMMENT '默认数据范围',
    status         TINYINT     NOT NULL DEFAULT 1,
    protected_flag TINYINT     NOT NULL DEFAULT 0 COMMENT '1 三员角色，不可授予',
    remark         VARCHAR(255)         DEFAULT NULL,
    create_time    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '角色';

CREATE TABLE sys_user_role (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '用户角色';

CREATE TABLE sys_menu (
    id        BIGINT      NOT NULL AUTO_INCREMENT,
    parent_id BIGINT      NOT NULL DEFAULT 0,
    name      VARCHAR(50) NOT NULL,
    type      CHAR(1)     NOT NULL COMMENT 'M 模块 C 菜单 B 按钮',
    path      VARCHAR(200)         DEFAULT NULL,
    component VARCHAR(200)         DEFAULT NULL,
    perm      VARCHAR(100)         DEFAULT NULL,
    icon      VARCHAR(50)          DEFAULT NULL,
    sort      INT         NOT NULL DEFAULT 0,
    visible   TINYINT     NOT NULL DEFAULT 1,
    status    TINYINT     NOT NULL DEFAULT 1,
    PRIMARY KEY (id),
    KEY idx_menu_parent (parent_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '菜单';

CREATE TABLE sys_role_menu (
    role_id BIGINT NOT NULL,
    menu_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, menu_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '角色菜单授权';

CREATE TABLE sys_dict_type (
    id     BIGINT      NOT NULL AUTO_INCREMENT,
    code   VARCHAR(50) NOT NULL,
    name   VARCHAR(50) NOT NULL,
    status TINYINT     NOT NULL DEFAULT 1,
    PRIMARY KEY (id),
    UNIQUE KEY uk_dict_type_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '字典分类';

CREATE TABLE sys_dict_item (
    id        BIGINT      NOT NULL AUTO_INCREMENT,
    type_code VARCHAR(50) NOT NULL,
    code      VARCHAR(50) NOT NULL,
    name      VARCHAR(50) NOT NULL,
    sort      INT         NOT NULL DEFAULT 0,
    status    TINYINT     NOT NULL DEFAULT 1,
    remark    VARCHAR(255)         DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_dict_item_type (type_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '字典项';

CREATE TABLE sys_param (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    param_key     VARCHAR(100) NOT NULL,
    param_name    VARCHAR(100) NOT NULL,
    param_value   VARCHAR(500)          DEFAULT NULL,
    default_value VARCHAR(500)          DEFAULT NULL,
    param_type    VARCHAR(20)  NOT NULL DEFAULT 'TEXT' COMMENT 'NUMBER/DECIMAL/TEXT/SWITCH',
    category      VARCHAR(20)  NOT NULL DEFAULT 'BUSINESS' COMMENT 'BUSINESS/API/SYSTEM',
    remark        VARCHAR(255)          DEFAULT NULL,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_param_key (param_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '参数配置';

CREATE TABLE sys_audit_log (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT                DEFAULT NULL,
    username    VARCHAR(50)  NOT NULL,
    module      VARCHAR(50)  NOT NULL,
    action      VARCHAR(50)  NOT NULL,
    target      VARCHAR(120)          DEFAULT NULL,
    result      VARCHAR(20)  NOT NULL,
    detail      VARCHAR(500)          DEFAULT NULL,
    ip          VARCHAR(64)           DEFAULT NULL,
    prev_hash   VARCHAR(64)           DEFAULT NULL,
    hash        VARCHAR(64)           DEFAULT NULL,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_audit_time (create_time),
    KEY idx_audit_user (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '操作日志（只追加）';

CREATE TABLE sys_login_log (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    username    VARCHAR(50) NOT NULL,
    real_name   VARCHAR(50)          DEFAULT NULL,
    dept_name   VARCHAR(100)         DEFAULT NULL,
    ip          VARCHAR(64)          DEFAULT NULL,
    client      VARCHAR(255)         DEFAULT NULL,
    login_type  VARCHAR(20) NOT NULL DEFAULT 'LOCAL',
    success     TINYINT     NOT NULL DEFAULT 1,
    fail_reason VARCHAR(200)         DEFAULT NULL,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_login_time (create_time),
    KEY idx_login_user (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '登录日志';

CREATE TABLE sys_grant_log (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NOT NULL,
    role_id     BIGINT                DEFAULT NULL,
    data_scope  VARCHAR(20)           DEFAULT NULL,
    expire_type VARCHAR(20)           DEFAULT NULL,
    reason      VARCHAR(255)          DEFAULT NULL,
    operator    VARCHAR(50)  NOT NULL,
    before_value VARCHAR(255)         DEFAULT NULL,
    after_value VARCHAR(255)          DEFAULT NULL,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_grant_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '授权台账';

-- ============================================================
-- 初始化数据
-- ============================================================

INSERT INTO sys_dept (id, parent_id, name, code, leader, data_scope, status, sort) VALUES
(1, 0, '省财政厅', '340000', '王主任', 'ALL', 1, 1),
(2, 1, '债务管理处', '340000-02', '李处长', 'DEPT', 1, 1),
(3, 1, '评审中心', '340000-03', '张主任', 'DEPT', 1, 2),
(4, 1, '监督局', '340000-04', '刘局长', 'DEPT', 1, 3);

INSERT INTO sys_role (id, code, name, data_scope, status, protected_flag, remark) VALUES
(1, 'SYS_ADMIN', '系统管理员', 'ALL', 1, 1, '流程、数据对接、建户、字典与参数；无安全策略与授权权限'),
(2, 'SEC_ADMIN', '安全管理员', 'ALL', 1, 1, '菜单、角色、授权与安全策略'),
(3, 'AUDIT_ADMIN', '审计管理员', 'ALL', 1, 1, '操作日志与登录日志，只读'),
(4, 'BIZ_USER', '财政人员', 'DEPT', 1, 0, '业务经办');

INSERT INTO sys_user (id, username, password, real_name, dept_id, phone, status, protected_flag) VALUES
(1, 'admin', '$2b$10$L56SyVBhdfCy3rnTKYMfku7UTArj2zBxCoJ4FvgZZg71DX7s9p4hC', '张伟（系统管理员）', 3, '13800000001', 1, 1),
(2, 'secadmin', '$2b$10$L56SyVBhdfCy3rnTKYMfku7UTArj2zBxCoJ4FvgZZg71DX7s9p4hC', '刘强（安全管理员）', 1, '13800000002', 1, 1),
(3, 'auditadmin', '$2b$10$L56SyVBhdfCy3rnTKYMfku7UTArj2zBxCoJ4FvgZZg71DX7s9p4hC', '王敏（审计管理员）', 4, '13800000003', 1, 1),
(4, 'bizuser', '$2b$10$L56SyVBhdfCy3rnTKYMfku7UTArj2zBxCoJ4FvgZZg71DX7s9p4hC', '李晨霞（财政经办）', 2, '13800000004', 1, 0);

INSERT INTO sys_user_role (user_id, role_id) VALUES (1, 1), (2, 2), (3, 3), (4, 4);

INSERT INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(1, 0, '首页', 'C', '/home', 'home/index', 'home:view', 'HomeFilled', 1, 1, 1),
(10, 0, '任务管理', 'M', '/task', NULL, NULL, 'Tickets', 10, 1, 1),
(11, 10, '任务列表', 'C', '/task/list', 'task/list', 'task:list', NULL, 1, 1, 1),
(12, 0, '任务执行监控', 'M', '/exec', NULL, NULL, 'Monitor', 20, 1, 1),
(13, 12, '执行任务列表', 'C', '/exec/list', 'exec/list', 'exec:list', NULL, 1, 1, 1),
(14, 0, '工作流配置', 'M', '/workflow', NULL, NULL, 'Share', 30, 1, 1),
(15, 14, '流程编排', 'C', '/workflow/design', 'workflow/design', 'workflow:design', NULL, 1, 1, 1),
(20, 0, '指标库', 'M', '/indicator', NULL, NULL, 'DataAnalysis', 40, 1, 1),
(21, 20, '指标定义', 'C', '/indicator/list', 'indicator/list', 'indicator:list', NULL, 1, 1, 1),
(22, 0, '规则库', 'M', '/rule', NULL, NULL, 'SetUp', 50, 1, 1),
(23, 22, '规则定义', 'C', '/rule/list', 'rule/list', 'rule:list', NULL, 1, 1, 1),
(24, 0, '债务知识库', 'M', '/knowledge', NULL, NULL, 'Collection', 60, 1, 1),
(25, 24, '知识库维护', 'C', '/knowledge/list', 'knowledge/list', 'knowledge:list', NULL, 1, 1, 1),
(30, 0, '人工复核', 'M', '/review', NULL, NULL, 'Checked', 70, 1, 1),
(31, 30, '复核工作台', 'C', '/review/workbench', 'review/workbench', 'review:workbench', NULL, 1, 1, 1),
(40, 0, '项目审核报告', 'M', '/report', NULL, NULL, 'Document', 80, 1, 1),
(41, 40, '报告管理', 'C', '/report/list', 'report/list', 'report:list', NULL, 1, 1, 1),
(50, 0, '系统管理', 'M', '/system', NULL, NULL, 'Setting', 90, 1, 1),
(51, 50, '用户管理', 'C', '/system/user', 'system/user', 'system:user:list', NULL, 1, 1, 1),
(52, 50, '角色管理', 'C', '/system/role', 'system/role', 'system:role:list', NULL, 2, 1, 1),
(53, 50, '菜单管理', 'C', '/system/menu', 'system/menu', 'system:menu:list', NULL, 3, 1, 1),
(54, 50, '用户授权', 'C', '/system/grant', 'system/grant', 'system:grant:list', NULL, 4, 1, 1),
(55, 50, '安全策略', 'C', '/system/policy', 'system/policy', 'system:policy:list', NULL, 5, 1, 1),
(56, 50, '数据字典', 'C', '/system/dict', 'system/dict', 'system:dict:list', NULL, 6, 1, 1),
(57, 50, '参数配置', 'C', '/system/param', 'system/param', 'system:param:list', NULL, 7, 1, 1),
(58, 50, '操作日志', 'C', '/system/audit', 'system/audit', 'system:audit:list', NULL, 8, 1, 1),
(59, 50, '登录日志', 'C', '/system/loginlog', 'system/loginlog', 'system:loginlog:list', NULL, 9, 1, 1);

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 1), (1, 10), (1, 11), (1, 12), (1, 13), (1, 14), (1, 15), (1, 50), (1, 51), (1, 56), (1, 57),
(2, 1), (2, 50), (2, 52), (2, 53), (2, 54), (2, 55),
(3, 1), (3, 50), (3, 58), (3, 59),
(4, 1), (4, 10), (4, 11), (4, 12), (4, 13), (4, 14), (4, 15), (4, 20), (4, 21),
(4, 22), (4, 23), (4, 24), (4, 25), (4, 30), (4, 31), (4, 40), (4, 41);

INSERT INTO sys_dict_type (code, name, status) VALUES
('project_type', '项目类型', 1),
('fund_field', '资金投向领域', 1),
('audit_conclusion', '审核结论', 1),
('report_status', '报告状态', 1);

INSERT INTO sys_dict_item (type_code, code, name, sort, status) VALUES
('project_type', 'NEW', '新建项目', 1, 1),
('project_type', 'RENEW', '续发项目', 2, 1),
('project_type', 'REFINANCE', '再融资项目', 3, 1),
('fund_field', 'TRAFFIC', '交通基础设施', 1, 1),
('fund_field', 'MUNICIPAL', '市政和产业园区基础设施', 2, 1),
('fund_field', 'AGRICULTURE', '农林水利', 3, 1),
('fund_field', 'SOCIAL', '社会事业', 4, 1),
('fund_field', 'ENERGY', '能源', 5, 1),
('audit_conclusion', 'PASS', '建议通过', 1, 1),
('audit_conclusion', 'REJECT', '建议不通过', 2, 1),
('audit_conclusion', 'INSUFFICIENT', '依据不足', 3, 1),
('report_status', 'DRAFT', '初稿', 1, 1),
('report_status', 'FINAL', '终稿', 2, 1),
('report_status', 'ARCHIVED', '已归档', 3, 1);

INSERT INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('task.concurrency', '任务执行并发度', '8', '8', 'NUMBER', 'BUSINESS', '单批次并行执行的项目数'),
('ai.confidence.threshold', 'AI 结论置信度阈值', '0.6', '0.6', 'DECIMAL', 'BUSINESS', '低于阈值自动转人工复核'),
('report.watermark.enabled', '报告水印开关', 'true', 'true', 'SWITCH', 'BUSINESS', '导出与打印是否叠加水印'),
('sys.session.idle-minutes', '会话空闲超时（分钟）', '30', '30', 'NUMBER', 'SYSTEM', '超过时长未操作自动登出'),
('integration.sync.batch-size', '数据同步批大小', '50', '50', 'NUMBER', 'API', '每次抽取的项目数');
