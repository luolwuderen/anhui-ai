-- ============================================================
-- V28 解析小模型接入（T04-19/20/21）
-- 敏感词库、命中留痕、解析任务分类字段、字典与按钮权限。可重复执行。
-- ============================================================

-- 1. 敏感词库：等级（红线/提示）与命中动作（拦截/提示）
CREATE TABLE IF NOT EXISTS biz_sensitive_word (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    word        VARCHAR(64) NOT NULL COMMENT '敏感词/否决项表述',
    category    VARCHAR(32) NOT NULL DEFAULT 'RED_LINE' COMMENT 'RED_LINE 红线 / RISK 风险提示',
    level       VARCHAR(16) NOT NULL DEFAULT 'RED' COMMENT 'RED 红线 / AMBER 提示',
    action      VARCHAR(16) NOT NULL DEFAULT 'BLOCK' COMMENT 'BLOCK 拦截 / WARN 提示',
    status      TINYINT     NOT NULL DEFAULT 1 COMMENT '1 启用 0 停用',
    remark      VARCHAR(200)         DEFAULT NULL,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sensitive_word (word),
    KEY idx_sensitive_status (status, level)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '敏感词与一票否决项';

INSERT IGNORE INTO biz_sensitive_word (word, category, level, action, status, remark) VALUES
('虚假申报', 'RED_LINE', 'RED', 'BLOCK', 1, '申报材料造假，一票否决'),
('重复申报', 'RED_LINE', 'RED', 'BLOCK', 1, '同一项目重复申报专项债券'),
('挪用专项资金', 'RED_LINE', 'RED', 'BLOCK', 1, '资金用途违规'),
('未批先建', 'RED_LINE', 'RED', 'BLOCK', 1, '未取得批复即开工'),
('一票否决', 'RED_LINE', 'RED', 'BLOCK', 1, '材料出现否决项表述'),
('收益覆盖不足', 'RISK', 'AMBER', 'WARN', 1, '收益测算偏低，需补充说明'),
('资本金不到位', 'RISK', 'AMBER', 'WARN', 1, '资本金来源需进一步核实');

-- 2. 命中留痕：先于规则引擎执行，红线命中即拦截
CREATE TABLE IF NOT EXISTS biz_parse_sensitive_hit (
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    parse_task_id BIGINT               DEFAULT NULL COMMENT '关联解析任务，独立扫描时为空',
    word          VARCHAR(64) NOT NULL,
    category      VARCHAR(32) NOT NULL,
    level         VARCHAR(16) NOT NULL,
    action        VARCHAR(16) NOT NULL,
    snippet       VARCHAR(300)         DEFAULT NULL COMMENT '命中上下文片段',
    create_time   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_hit_task (parse_task_id),
    KEY idx_hit_time (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '敏感词命中留痕';

-- 3. 解析任务补充分类结果
SET @add_doc_type := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_parse_task ADD COLUMN doc_type VARCHAR(32) DEFAULT NULL COMMENT ''材料类型'' AFTER parse_route',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_parse_task' AND COLUMN_NAME = 'doc_type'
);
PREPARE stmt_doc_type FROM @add_doc_type;
EXECUTE stmt_doc_type;
DEALLOCATE PREPARE stmt_doc_type;

SET @add_doc_conf := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_parse_task ADD COLUMN doc_type_confidence DECIMAL(5,4) DEFAULT NULL COMMENT ''分类置信度'' AFTER doc_type',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_parse_task' AND COLUMN_NAME = 'doc_type_confidence'
);
PREPARE stmt_doc_conf FROM @add_doc_conf;
EXECUTE stmt_doc_conf;
DEALLOCATE PREPARE stmt_doc_conf;

SET @add_classify_method := (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE biz_parse_task ADD COLUMN classify_method VARCHAR(16) DEFAULT NULL COMMENT ''MODEL/RULE/MANUAL'' AFTER doc_type_confidence',
              'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_parse_task' AND COLUMN_NAME = 'classify_method'
);
PREPARE stmt_classify_method FROM @add_classify_method;
EXECUTE stmt_classify_method;
DEALLOCATE PREPARE stmt_classify_method;

-- 4. 字典：材料类型
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('doc_material_type', '材料类型', 1);

INSERT IGNORE INTO sys_dict_item (type_code, code, name, sort, status, remark) VALUES
('doc_material_type', 'IMPLEMENT_PLAN', '项目实施方案', 1, 1, 'blue'),
('doc_material_type', 'FINANCE_REPORT', '财务评估报告', 2, 1, 'green'),
('doc_material_type', 'LEGAL_OPINION', '法律意见书', 3, 1, 'purple'),
('doc_material_type', 'OTHER', '其他材料', 4, 1, 'gray');

-- 5. 按钮权限：分类、敏感词扫描、多模态解析
INSERT IGNORE INTO sys_menu (id, parent_id, name, type, path, component, perm, icon, sort, visible, status) VALUES
(6203, 62, '文档分类', 'B', NULL, NULL, 'parse:classify', NULL, 3, 0, 1),
(6204, 62, '敏感词扫描', 'B', NULL, NULL, 'parse:sensitive:scan', NULL, 4, 0, 1),
(6205, 62, '多模态解析', 'B', NULL, NULL, 'parse:multimodal', NULL, 5, 0, 1);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 6203), (1, 6204), (1, 6205),
(4, 6203), (4, 6204), (4, 6205);
