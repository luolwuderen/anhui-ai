-- ============================================================
-- V53 报告模板结论逻辑配置：补齐默认判定规则
-- 说明：幂等。仅对缺少 $.logic 路径的模板与「当前版本」快照补齐，可重复执行。
--      历史版本快照（V1.0 等）保持原样，不回写，以保证版本链真实。
-- ============================================================

-- 1. 模板主表：为缺少 $.logic 的 config_json 追加默认判定规则（原型默认 4 条）
UPDATE biz_report_template
SET config_json = JSON_SET(
        config_json,
        '$.logic',
        CAST('[{"on":1,"txt":"全部二级审核项结论均为「通过」→ 建议通过"},{"on":1,"txt":"任一关键二级审核项结论为「不通过」且命中一票否决 → 建议不通过"},{"on":1,"txt":"存在二级审核项结论为「依据不足」→ 依据不足（待复核）"},{"on":0,"txt":"本息覆盖倍数 < 1.0 → 建议不通过"}]' AS JSON)
    )
WHERE config_json IS NOT NULL
  AND JSON_VALID(config_json)
  AND JSON_CONTAINS_PATH(config_json, 'one', '$.logic') = 0;

-- 2. 当前版本快照同步：与线上模板保持一致；仅补当前版本（version_no = 模板当前 version）
UPDATE biz_report_template_version v
    JOIN biz_report_template t ON t.id = v.template_id
SET v.config_json = JSON_SET(
        v.config_json,
        '$.logic',
        JSON_EXTRACT(t.config_json, '$.logic')
    )
WHERE v.version_no = t.version
  AND v.config_json IS NOT NULL
  AND JSON_VALID(v.config_json)
  AND JSON_CONTAINS_PATH(v.config_json, 'one', '$.logic') = 0
  AND JSON_CONTAINS_PATH(t.config_json, 'one', '$.logic') = 1;
