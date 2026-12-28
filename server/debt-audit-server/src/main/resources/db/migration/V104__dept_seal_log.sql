-- ============================================================
-- V104：部门印章变更记录
-- 原型“单位印章查看”弹窗展示最近变更；记录由后端上传/更换/移除动作写入。
-- 可重复执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS sys_dept_seal_log (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    dept_id       BIGINT       NOT NULL COMMENT '部门 ID（sys_dept.id）',
    action        VARCHAR(20)  NOT NULL COMMENT '动作：UPLOAD/REPLACE/REMOVE',
    operator_id   BIGINT       DEFAULT NULL COMMENT '操作人 ID',
    operator_name VARCHAR(50)  DEFAULT NULL COMMENT '操作人姓名快照',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (id),
    KEY idx_dept_seal_log (dept_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '部门印章变更记录';

-- 印章动作字典
INSERT INTO sys_dict_type (code, name, status, tenant_id)
SELECT 'dept_seal_action', '部门印章动作', 1, 1
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_type WHERE code = 'dept_seal_action' AND tenant_id = 1
);

INSERT INTO sys_dict_item (type_code, code, name, sort, status, tenant_id, remark)
SELECT 'dept_seal_action', seed.code, seed.name, seed.sort, 1, 1, NULL
FROM (
    SELECT 'UPLOAD' AS code, '上传' AS name, 1 AS sort
    UNION ALL SELECT 'REPLACE', '更换', 2
    UNION ALL SELECT 'REMOVE', '移除', 3
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item d
    WHERE d.type_code = 'dept_seal_action' AND d.code = seed.code AND d.tenant_id = 1
);
