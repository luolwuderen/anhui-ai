-- V68 统一指标提取提示词契约
-- 指标级提示词只描述业务提取要求，JSON 字段由系统级 INDICATOR 提示词统一定义。
-- 仅修正系统生成的旧默认提示词，不覆盖用户自定义内容；重复执行不会重复更新。

UPDATE biz_indicator
SET prompt_extract = CONCAT(
        '基于上述片段，提取「', name,
        '」字段值。要求：与原文完全一致，不得改写；未取到时留空，不得编造。'
    )
WHERE extract_mode = 'LLM'
  AND prompt_extract = CONCAT(
        '基于上述片段，提取「', name,
        '」字段值。要求：与原文完全一致，不得改写；以 JSON 输出 {"指标":"',
        name, '","值":"...","依据片段":"..."}。'
    );
