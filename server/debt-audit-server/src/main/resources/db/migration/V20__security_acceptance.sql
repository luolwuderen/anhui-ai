-- ============================================================
-- V20 M9 安全合规与一期验收
-- 安全策略（历史版本）、用户安全状态、会话、SSO 票据、插件、
-- 等保自查条款、验收用例，以及字典、菜单、角色授权与演示数据。
-- 脚本可重复执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS sys_security_policy (
    id                       BIGINT      NOT NULL AUTO_INCREMENT,
    version                  INT         NOT NULL COMMENT '策略版本号',
    password_min_length      INT         NOT NULL DEFAULT 8 COMMENT '口令最小长度',
    password_complexity      VARCHAR(20) NOT NULL DEFAULT 'THREE_OF_FOUR' COMMENT 'THREE_OF_FOUR/ALL_FOUR/LENGTH_ONLY',
    password_expire_days     INT         NOT NULL DEFAULT 90 COMMENT '口令有效期（天，0 表示不过期）',
    password_history_count   INT         NOT NULL DEFAULT 2 COMMENT '历史口令重复限制次数',
    force_change_first_login TINYINT     NOT NULL DEFAULT 1 COMMENT '首次登录是否强制改密',
    login_fail_threshold     INT         NOT NULL DEFAULT 5 COMMENT '失败锁定阈值',
    lock_minutes             INT         NOT NULL DEFAULT 30 COMMENT '锁定时长（分钟）',
    fail_reset_minutes       INT         NOT NULL DEFAULT 1440 COMMENT '失败计数清零周期（分钟）',
    unlock_reason_required   TINYINT     NOT NULL DEFAULT 1 COMMENT '解锁是否须填写原因',
    captcha_enabled          TINYINT     NOT NULL DEFAULT 1 COMMENT '是否启用验证码',
    session_idle_minutes     INT         NOT NULL DEFAULT 30 COMMENT '会话空闲超时（分钟）',
    concurrent_session_limit INT         NOT NULL DEFAULT 1 COMMENT '并发会话数',
    login_mode               VARCHAR(30) NOT NULL DEFAULT 'SSO_AND_LOCAL' COMMENT 'SSO_AND_LOCAL/SSO_ONLY',
    login_audit_scope        VARCHAR(20) NOT NULL DEFAULT 'ALL' COMMENT 'ALL/FAIL_ONLY',
    current_flag             TINYINT     NOT NULL DEFAULT 1 COMMENT '1 当前生效',
    operator                 VARCHAR(50)          DEFAULT NULL COMMENT '变更人',
    change_reason            VARCHAR(255)         DEFAULT NULL COMMENT '变更说明',
    create_time              DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_policy_version (version),
    KEY idx_policy_current (current_flag)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '安全策略（含历史版本）';

INSERT INTO sys_security_policy
(version, password_min_length, password_complexity, password_expire_days, password_history_count,
 force_change_first_login, login_fail_threshold, lock_minutes, fail_reset_minutes, unlock_reason_required,
 captcha_enabled, session_idle_minutes, concurrent_session_limit, login_mode, login_audit_scope,
 current_flag, operator, change_reason)
SELECT 1, 8, 'THREE_OF_FOUR', 90, 2, 1, 5, 30, 1440, 1, 1, 30, 1, 'SSO_AND_LOCAL', 'ALL',
       1, 'init', '初始化默认策略'
WHERE NOT EXISTS (SELECT 1 FROM sys_security_policy);

CREATE TABLE IF NOT EXISTS sys_user_security (
    user_id              BIGINT   NOT NULL,
    fail_count           INT      NOT NULL DEFAULT 0 COMMENT '连续登录失败次数',
    lock_until           DATETIME          DEFAULT NULL COMMENT '锁定截止时间',
    password_update_time DATETIME          DEFAULT NULL COMMENT '口令最近修改时间',
    must_change_password TINYINT  NOT NULL DEFAULT 0 COMMENT '1 首次登录须改密',
    last_fail_time       DATETIME          DEFAULT NULL COMMENT '最近失败时间',
    update_time          DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '用户安全状态';

INSERT INTO sys_user_security (user_id, fail_count, password_update_time, must_change_password)
SELECT u.id, 0, COALESCE(u.update_time, NOW()), 0
FROM sys_user u
WHERE NOT EXISTS (SELECT 1 FROM sys_user_security s WHERE s.user_id = u.id);

CREATE TABLE IF NOT EXISTS sys_password_history (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    user_id       BIGINT       NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_password_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '历史口令';

CREATE TABLE IF NOT EXISTS sys_user_session (
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    user_id          BIGINT      NOT NULL,
    jti              VARCHAR(64) NOT NULL COMMENT '令牌唯一标识',
    login_type       VARCHAR(20) NOT NULL DEFAULT 'LOCAL' COMMENT 'LOCAL/SSO',
    ip               VARCHAR(64)          DEFAULT NULL,
    login_time       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_active_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status           TINYINT     NOT NULL DEFAULT 1 COMMENT '1 有效 0 已失效',
    logout_time      DATETIME             DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_session_jti (jti),
    KEY idx_session_user (user_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '在线会话';

CREATE TABLE IF NOT EXISTS sys_sso_ticket (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    ticket      VARCHAR(64)  NOT NULL,
    payload     VARCHAR(1000) NOT NULL COMMENT 'SM4 加密后的票据载荷',
    signature   VARCHAR(128) NOT NULL COMMENT 'SM3-HMAC 签名',
    expire_time DATETIME     NOT NULL,
    used        TINYINT      NOT NULL DEFAULT 0,
    used_time   DATETIME              DEFAULT NULL,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sso_ticket (ticket),
    KEY idx_sso_expire (expire_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '统一身份认证票据';

CREATE TABLE IF NOT EXISTS sys_plugin (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    code           VARCHAR(50)  NOT NULL,
    name           VARCHAR(100) NOT NULL,
    purpose        VARCHAR(255)          DEFAULT NULL,
    version        VARCHAR(30)  NOT NULL,
    file_name      VARCHAR(200) NOT NULL,
    file_size      BIGINT       NOT NULL DEFAULT 0,
    sm3            VARCHAR(64)           DEFAULT NULL COMMENT '安装包 SM3 摘要',
    signature      VARCHAR(128)          DEFAULT NULL COMMENT 'SM3-HMAC 签名',
    storage_path   VARCHAR(300)          DEFAULT NULL,
    download_count INT          NOT NULL DEFAULT 0,
    status         TINYINT      NOT NULL DEFAULT 1,
    install_tip    VARCHAR(500)          DEFAULT NULL,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_plugin_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '客户端插件';

INSERT IGNORE INTO sys_plugin (code, name, purpose, version, file_name, storage_path, install_tip, status) VALUES
('READER', '版式文件阅读器', '在线查看 PDF / OFD 等申报材料原件', 'V3.2.1', 'debt-reader-3.2.1.zip', 'data/plugins/debt-reader-3.2.1.zip', '安装后请刷新浏览器；如安装失败请以管理员身份运行。', 1),
('SEAL', '电子印章客户端', '签章核验与用印（含 UKey 驱动）', 'V2.4.0', 'debt-seal-2.4.0.zip', 'data/plugins/debt-seal-2.4.0.zip', '安装前请先插入 UKey；如安装失败请退出杀毒软件后重试。', 1),
('SCANNER', '扫描仪 / 高拍仪驱动包', '材料扫描上传，支持主流国产设备', 'V1.8.3', 'debt-scanner-1.8.3.zip', 'data/plugins/debt-scanner-1.8.3.zip', '驱动安装完成后需重启浏览器。', 1),
('SMCTRL', '国密安全控件', '登录加密、证书调用与报文签名', 'V4.0.2', 'debt-smctrl-4.0.2.zip', 'data/plugins/debt-smctrl-4.0.2.zip', '控件须以管理员身份安装，安装完成后重新打开浏览器。', 1);

CREATE TABLE IF NOT EXISTS sys_compliance_item (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    category       VARCHAR(50)  NOT NULL COMMENT '条款分类',
    clause_no      VARCHAR(30)  NOT NULL COMMENT '条款号',
    requirement    VARCHAR(500) NOT NULL COMMENT '条款要求',
    check_method   VARCHAR(500)          DEFAULT NULL COMMENT '检查方法',
    result         VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/PASS/FAIL/RISK/NA',
    level          VARCHAR(20)  NOT NULL DEFAULT 'MEDIUM' COMMENT 'HIGH/MEDIUM/LOW',
    evidence       VARCHAR(500)          DEFAULT NULL COMMENT '证据与说明',
    rectify_status VARCHAR(20)  NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN/DOING/DONE/NA',
    owner          VARCHAR(50)           DEFAULT NULL,
    operator       VARCHAR(50)           DEFAULT NULL,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_compliance_clause (clause_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '等保自查条款';

INSERT IGNORE INTO sys_compliance_item (category, clause_no, requirement, check_method, result, level, evidence, rectify_status, owner) VALUES
('IDENT', 'IDENT-01', '用户身份标识唯一，账号与自然人一一对应', '核对 sys_user 唯一索引与建户流程', 'PASS', 'HIGH', '账号唯一索引 uk_user_username 已生效；建户须填写姓名与部门', 'DONE', '安全管理员'),
('IDENT', 'IDENT-02', '采用口令+验证码鉴别，口令使用不可逆算法存储', '检查登录接口与口令存储', 'PASS', 'HIGH', 'BCrypt 存储口令；安全策略启用图形验证码', 'DONE', '安全管理员'),
('IDENT', 'IDENT-03', '统一身份认证票据一次性使用、限时失效并校验签名', '检查票据签发与回调校验逻辑', 'PASS', 'HIGH', '票据 120 秒失效、SM4 加密、SM3-HMAC 签名、使用后置为已用', 'DONE', '安全管理员'),
('IDENT', 'IDENT-04', '登录失败达到阈值锁定账号，解锁须填写原因', '连续错误登录触发锁定', 'PASS', 'MEDIUM', '默认 5 次失败锁定 30 分钟，失败计数按策略清零', 'DONE', '安全管理员'),
('ACCESS', 'ACCESS-01', '三员分立，建户与授权分离', '核对角色与菜单授权', 'PASS', 'HIGH', '系统管理员建户、安全管理员授权，互不越权', 'DONE', '安全管理员'),
('ACCESS', 'ACCESS-02', '菜单与按钮级权限校验，后端接口逐项鉴权', '抽查接口 @PreAuthorize 配置', 'PASS', 'HIGH', '全部写接口配置权限点与审计日志', 'DONE', '安全管理员'),
('ACCESS', 'ACCESS-03', '数据范围按部门/本人过滤，越权访问被拦截并留痕', '使用不同数据范围账号验证', 'PASS', 'MEDIUM', '@DataScope 统一过滤，越权请求返回 403 并写审计日志', 'DONE', '安全管理员'),
('ACCESS', 'ACCESS-04', '受保护账号与角色不可停用、删除或重置口令', '对三员账号执行停用/重置操作', 'PASS', 'HIGH', '受保护账号操作被拒绝并提示', 'DONE', '安全管理员'),
('AUDIT', 'AUDIT-01', '操作日志覆盖八类行为域，只追加不可修改删除', '检查日志表与审计切面', 'PASS', 'HIGH', 'sys_audit_log 仅提供查询与导出，无更新删除接口', 'DONE', '审计管理员'),
('AUDIT', 'AUDIT-02', '登录日志记录成功与失败尝试、来源 IP 与终端', '查看登录日志页面与表数据', 'PASS', 'MEDIUM', '本地/统一认证登录均记录，失败原因可追溯', 'DONE', '审计管理员'),
('AUDIT', 'AUDIT-03', '审计日志采用哈希链完整性保护', '校验 prev_hash/hash 链式关系', 'PASS', 'MEDIUM', '每条日志以前一条哈希作为输入生成 SHA-256 哈希', 'DONE', '审计管理员'),
('AUDIT', 'AUDIT-04', '日志留存不少于 6 个月，导出行为再次留痕', '检查导出接口与留存策略', 'PASS', 'MEDIUM', '导出接口写审计日志；生产按 180 天以上留存', 'DONE', '审计管理员'),
('INTEGRITY', 'INTEGRITY-01', '报告终稿锁定并记录版本与签章信息', '归档后尝试修改报告内容', 'PASS', 'HIGH', '仅终稿可归档，归档后内容锁定并记录版本', 'DONE', '系统管理员'),
('INTEGRITY', 'INTEGRITY-02', '关键配置与规则变更记录变更前后值', '查看策略与规则变更记录', 'PASS', 'MEDIUM', '安全策略保存写审计日志并保留历史版本', 'DONE', '安全管理员'),
('CONFIDENTIAL', 'CONFIDENTIAL-01', '敏感字段展示脱敏（手机号、项目金额）', '使用受限数据范围账号查看列表', 'PASS', 'MEDIUM', '手机号中间四位掩码；金额按角色授权脱敏', 'DONE', '安全管理员'),
('CONFIDENTIAL', 'CONFIDENTIAL-02', '登录票据采用国密算法加密与签名', '抓取票据并尝试重放/篡改', 'PASS', 'HIGH', 'SM4-CBC 加密载荷，SM3-HMAC 签名，重放与篡改均被拒绝', 'DONE', '安全管理员'),
('INTRUSION', 'INTRUSION-01', '参数化查询防注入，上传文件类型与大小校验', '对查询接口执行注入探测', 'PASS', 'HIGH', 'MyBatis 参数绑定；导入仅接受白名单格式', 'DONE', '系统管理员'),
('BACKUP', 'BACKUP-01', '数据库每日备份、异地存放，恢复须双人复核', '查看备份策略与恢复流程', 'RISK', 'HIGH', '本地已具备备份脚本，异地存储与双人复核待生产环境落实', 'OPEN', '运维管理员'),
('MANAGE', 'MANAGE-01', '安全策略变更即时生效并留存历史版本', '修改策略后验证登录行为并查看历史', 'PASS', 'HIGH', '策略版本化存储，登录与接口即时读取当前策略', 'DONE', '安全管理员'),
('MANAGE', 'MANAGE-02', '插件安装包经国密签名校验后方可下载', '篡改安装包后尝试下载', 'PASS', 'MEDIUM', '下载前校验 SM3 摘要与 SM3-HMAC 签名，校验失败拒绝下载', 'DONE', '安全管理员');

CREATE TABLE IF NOT EXISTS sys_acceptance_case (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    case_no       VARCHAR(30)  NOT NULL,
    module        VARCHAR(50)  NOT NULL,
    name          VARCHAR(200) NOT NULL,
    steps         VARCHAR(1000)         DEFAULT NULL,
    expected      VARCHAR(500)          DEFAULT NULL,
    result        VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/PASS/FAIL/BLOCKED',
    executor      VARCHAR(50)           DEFAULT NULL,
    execute_time  DATETIME              DEFAULT NULL,
    defect_level  VARCHAR(20)           DEFAULT NULL COMMENT 'P1/P2/P3/P4',
    remark        VARCHAR(500)          DEFAULT NULL,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_acceptance_case_no (case_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '一期验收用例';

INSERT IGNORE INTO sys_acceptance_case (case_no, module, name, steps, expected, result, executor, execute_time, defect_level, remark) VALUES
('AC-001', 'LOGIN', '本地账号登录（口令+验证码）', '打开登录页，输入 admin / Admin@123 与图形验证码后登录', '登录成功并进入首页工作台，登录日志记录成功', 'PASS', '测试组', '2026-12-10 09:10:00', NULL, ''),
('AC-002', 'LOGIN', '连续失败锁定与解锁', '连续 5 次输入错误口令，再使用正确口令登录', '账号按策略锁定，提示剩余锁定时长', 'PASS', '测试组', '2026-12-10 09:20:00', NULL, ''),
('AC-003', 'LOGIN', '统一身份认证票据免密登录', '登录页选择统一身份认证演示账号，获取票据并回调', '免密进入系统，票据二次使用被拒绝', 'PASS', '测试组', '2026-12-10 09:35:00', NULL, ''),
('AC-004', 'SECURITY', '三员分立与待授权账号', '系统管理员新建账号，安全管理员完成授权后登录', '未授权不可登录，授权后按角色显示菜单', 'PASS', '测试组', '2026-12-10 10:00:00', NULL, ''),
('AC-005', 'SECURITY', '角色授权即时生效（免重登）', '调整角色菜单权限后在原会话刷新页面', '权限与菜单即时生效，无需重新登录', 'PASS', '测试组', '2026-12-10 10:20:00', NULL, ''),
('AC-006', 'SECURITY', '按钮级权限与越权拦截', '无权限账号调用写接口并检查页面按钮', '按钮不可见，接口返回 403 且记录审计日志', 'PASS', '测试组', '2026-12-10 10:35:00', NULL, ''),
('AC-007', 'TASK', '任务创建、项目导入与发布', '新建任务并导入项目，保存后发布', '任务状态变为已发布，项目关联正确', 'PASS', '测试组', '2026-12-10 11:00:00', NULL, ''),
('AC-008', 'EXEC', '任务执行、终止与重跑', '启动任务执行，中途终止后重跑', '执行状态与耗时正确，执行记录可追溯', 'PASS', '测试组', '2026-12-10 11:30:00', NULL, ''),
('AC-009', 'REVIEW', '人工复核确认与意见留痕', '进入人工复核工作台，逐项调整结论并提交', '结论与意见保存成功，复核轨迹完整', 'PASS', '测试组', '2026-12-10 14:00:00', NULL, ''),
('AC-010', 'REPORT', '报告生成、下载、归档与案例标记', '生成初稿、终稿并下载，归档后标记典型案例', '下载文件命名与内容符合规则，归档后锁定', 'PASS', '测试组', '2026-12-10 14:40:00', NULL, ''),
('AC-011', 'CONFIG', '指标提取与规则测试', '维护指标与规则，执行规则测试用例', '测试结果与预期一致，未通过规则不可保存', 'PASS', '测试组', '2026-12-10 15:20:00', NULL, ''),
('AC-012', 'PILOT', '试点批次运行与报告导出', '新建试点批次并启动，完成抽检后导出报告', '批次状态正确，抽检一致率不低于 90%', 'PASS', '测试组', '2026-12-10 16:00:00', NULL, ''),
('AC-013', 'SYNC', '项目数据同步与结果回传', '执行数据同步与审核结果回传', '同步数量与状态正确，异常可重试', 'PASS', '测试组', '2026-12-10 16:30:00', NULL, ''),
('AC-014', 'SECURITY', '安全策略保存、即时生效与历史恢复', '修改会话超时与锁定阈值后保存，再恢复历史版本', '新会话按新策略生效，历史版本可恢复', 'PASS', '测试组', '2026-12-10 17:00:00', NULL, ''),
('AC-015', 'SECURITY', '插件列表与国密签名校验下载', '登录页打开插件下载并下载安装包', '列表展示名称/用途/版本/大小，签名校验通过', 'PASS', '测试组', '2026-12-10 17:15:00', NULL, ''),
('AC-016', 'ACCEPTANCE', '等保自查结论更新与导出', '更新条款结论与整改状态并导出自查表', '统计联动正确，导出文件含最新结论', 'PENDING', NULL, NULL, NULL, '待验收演练执行'),
('AC-017', 'ACCEPTANCE', '验收用例执行与报告导出', '批量执行剩余验收用例并导出验收报告', '执行结果与统计一致，报告可归档', 'PENDING', NULL, NULL, NULL, '待验收演练执行'),
('AC-018', 'OPS', '备份恢复与回滚演练', '按运维手册执行备份恢复与版本回滚演练', '数据完整恢复，回滚后服务可用', 'PENDING', NULL, NULL, NULL, '待上线演练执行');

-- 字典分类与字典项
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('password_complexity', '口令复杂度', 1),
('login_mode', '登录方式', 1),
('login_audit_scope', '登录审计范围', 1),
('compliance_category', '等保条款分类', 1),
('compliance_result', '等保自查结论', 1),
('compliance_level', '等保条款级别', 1),
('rectify_status', '整改状态', 1),
('acceptance_module', '验收用例模块', 1),
('acceptance_result', '验收执行结果', 1),
('defect_level', '缺陷级别', 1);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT t.type_code, t.code, t.name, t.sort, 1, t.remark
FROM (
    SELECT 'password_complexity' AS type_code, 'THREE_OF_FOUR' AS code, '四类取三类' AS name, 1 AS sort, '' AS remark
    UNION ALL SELECT 'password_complexity', 'ALL_FOUR', '四类全包含', 2, ''
    UNION ALL SELECT 'password_complexity', 'LENGTH_ONLY', '仅长度限制', 3, ''
    UNION ALL SELECT 'login_mode', 'SSO_AND_LOCAL', '统一身份认证 + 本地账号', 1, ''
    UNION ALL SELECT 'login_mode', 'SSO_ONLY', '仅统一身份认证', 2, ''
    UNION ALL SELECT 'login_audit_scope', 'ALL', '全部记录', 1, ''
    UNION ALL SELECT 'login_audit_scope', 'FAIL_ONLY', '仅记录失败', 2, ''
    UNION ALL SELECT 'compliance_category', 'IDENT', '身份鉴别', 1, ''
    UNION ALL SELECT 'compliance_category', 'ACCESS', '访问控制', 2, ''
    UNION ALL SELECT 'compliance_category', 'AUDIT', '安全审计', 3, ''
    UNION ALL SELECT 'compliance_category', 'INTEGRITY', '数据完整性', 4, ''
    UNION ALL SELECT 'compliance_category', 'CONFIDENTIAL', '数据保密性', 5, ''
    UNION ALL SELECT 'compliance_category', 'INTRUSION', '入侵防范', 6, ''
    UNION ALL SELECT 'compliance_category', 'BACKUP', '备份恢复', 7, ''
    UNION ALL SELECT 'compliance_category', 'MANAGE', '安全管理', 8, ''
    UNION ALL SELECT 'compliance_result', 'PENDING', '待自查', 1, 'gray'
    UNION ALL SELECT 'compliance_result', 'PASS', '符合', 2, 'green'
    UNION ALL SELECT 'compliance_result', 'FAIL', '不符合', 3, 'red'
    UNION ALL SELECT 'compliance_result', 'RISK', '存在风险', 4, 'amber'
    UNION ALL SELECT 'compliance_result', 'NA', '不适用', 5, 'gray'
    UNION ALL SELECT 'compliance_level', 'HIGH', '高', 1, 'red'
    UNION ALL SELECT 'compliance_level', 'MEDIUM', '中', 2, 'amber'
    UNION ALL SELECT 'compliance_level', 'LOW', '低', 3, 'blue'
    UNION ALL SELECT 'rectify_status', 'OPEN', '待整改', 1, 'red'
    UNION ALL SELECT 'rectify_status', 'DOING', '整改中', 2, 'amber'
    UNION ALL SELECT 'rectify_status', 'DONE', '已整改', 3, 'green'
    UNION ALL SELECT 'rectify_status', 'NA', '无需整改', 4, 'gray'
    UNION ALL SELECT 'acceptance_module', 'LOGIN', '登录认证', 1, ''
    UNION ALL SELECT 'acceptance_module', 'SECURITY', '权限与安全', 2, ''
    UNION ALL SELECT 'acceptance_module', 'TASK', '任务管理', 3, ''
    UNION ALL SELECT 'acceptance_module', 'EXEC', '执行监控', 4, ''
    UNION ALL SELECT 'acceptance_module', 'REVIEW', '人工复核', 5, ''
    UNION ALL SELECT 'acceptance_module', 'REPORT', '报告管理', 6, ''
    UNION ALL SELECT 'acceptance_module', 'CONFIG', '指标与规则', 7, ''
    UNION ALL SELECT 'acceptance_module', 'PILOT', '试点与质量', 8, ''
    UNION ALL SELECT 'acceptance_module', 'SYNC', '数据对接', 9, ''
    UNION ALL SELECT 'acceptance_module', 'ACCEPTANCE', '验收管理', 10, ''
    UNION ALL SELECT 'acceptance_module', 'OPS', '运维保障', 11, ''
    UNION ALL SELECT 'acceptance_result', 'PENDING', '待执行', 1, 'gray'
    UNION ALL SELECT 'acceptance_result', 'PASS', '通过', 2, 'green'
    UNION ALL SELECT 'acceptance_result', 'FAIL', '未通过', 3, 'red'
    UNION ALL SELECT 'acceptance_result', 'BLOCKED', '阻塞', 4, 'amber'
    UNION ALL SELECT 'defect_level', 'P1', 'P1 严重', 1, 'red'
    UNION ALL SELECT 'defect_level', 'P2', 'P2 高', 2, 'amber'
    UNION ALL SELECT 'defect_level', 'P3', 'P3 中', 3, 'blue'
    UNION ALL SELECT 'defect_level', 'P4', 'P4 低', 4, 'gray'
) t
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item d WHERE d.type_code = t.type_code AND d.code = t.code
);

-- 统一身份认证参数（生产环境替换为真实地址与密钥）
INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('sso.mode', '统一身份认证模式', 'MOCK', 'REDIRECT', 'TEXT', 'API', 'MOCK 演示模式；生产切换为 REDIRECT'),
('sso.authorize-url', '统一身份认证授权地址', 'https://sso.example.gov.cn/authorize', 'https://sso.example.gov.cn/authorize', 'TEXT', 'API', '省统一身份认证平台授权地址'),
('sso.app-id', '统一身份认证应用标识', 'debt-audit-ai', 'debt-audit-ai', 'TEXT', 'API', '接入应用标识'),
('sso.mock-username', '演示模式默认账号', 'admin', 'admin', 'TEXT', 'API', '仅 MOCK 模式使用'),
('sso.ticket-ttl-seconds', '票据有效期（秒）', '120', '120', 'NUMBER', 'API', '票据一次性使用，超时失效');

-- 菜单：验收管理、等保自查、验收用例；安全策略按钮
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(80, 0, '验收管理', 'M', '/acceptance-root', NULL, NULL, NULL, 95, 1, 1),
(81, 80, '等保自查', 'C', '/acceptance/compliance', 'acceptance/compliance', 'compliance:list', NULL, 1, 1, 1),
(82, 80, '验收用例', 'C', '/acceptance/cases', 'acceptance/cases', 'acceptance:list', NULL, 2, 1, 1),
(8101, 81, '更新自查结论', 'B', NULL, NULL, 'compliance:update', NULL, 1, 0, 1),
(8102, 81, '导出自查表', 'B', NULL, NULL, 'compliance:export', NULL, 2, 0, 1),
(8201, 82, '执行验收用例', 'B', NULL, NULL, 'acceptance:execute', NULL, 1, 0, 1),
(8202, 82, '导出验收报告', 'B', NULL, NULL, 'acceptance:export', NULL, 2, 0, 1),
(5501, 55, '保存安全策略', 'B', NULL, NULL, 'system:policy:save', NULL, 1, 0, 1),
(5502, 55, '恢复历史版本', 'B', NULL, NULL, 'system:policy:restore', NULL, 2, 0, 1);

-- 安全策略配置权归安全管理员；验收管理授予系统管理员与安全管理员
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(2, 5501), (2, 5502),
(1, 80), (1, 81), (1, 82), (1, 8101), (1, 8102), (1, 8201), (1, 8202),
(2, 80), (2, 81), (2, 82), (2, 8101), (2, 8102), (2, 8201), (2, 8202);
