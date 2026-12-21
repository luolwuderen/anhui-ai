-- ============================================================
-- V24 报告 PDF 固化、水印与电子签章留痕
-- 说明：仅新建表与字典，可重复执行
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_audit_report_pdf (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    report_id        BIGINT       NOT NULL COMMENT '报告ID',
    pdf_content      LONGBLOB     NOT NULL COMMENT 'PDF 文件（终稿固化）',
    pdf_sm3          VARCHAR(64)  NOT NULL COMMENT 'PDF 文件摘要（SM3）',
    pdf_size         INT          NOT NULL DEFAULT 0 COMMENT '文件字节数',
    content_sm3      VARCHAR(64)           DEFAULT NULL COMMENT '正文摘要（SM3，签章依据）',
    sign_mode        VARCHAR(20)  NOT NULL DEFAULT 'HASH' COMMENT '签章方式 HASH 摘要留痕 / CA 电子签章',
    sign_no          VARCHAR(64)           DEFAULT NULL COMMENT '签章流水号',
    sign_org         VARCHAR(120)          DEFAULT NULL COMMENT '签章机构',
    sign_time        DATETIME              DEFAULT NULL COMMENT '签章时间',
    export_count     INT          NOT NULL DEFAULT 0 COMMENT '累计下载次数',
    last_export_time DATETIME              DEFAULT NULL COMMENT '最近下载时间',
    create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_report_pdf (report_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '报告 PDF 与签章留痕';

-- ============================================================
-- 字典：签章方式（前端按字典渲染，禁止硬编码）
-- ============================================================
INSERT IGNORE INTO sys_dict_type (code, name, status) VALUES
('report_sign_mode', '报告签章方式', 1);

INSERT IGNORE INTO sys_dict_item (type_code, code, name, sort, status, remark) VALUES
('report_sign_mode', 'HASH', '摘要留痕（未接入电子签章）', 1, 1, 'amber'),
('report_sign_mode', 'CA', '电子签章', 2, 1, 'green');
