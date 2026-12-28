-- ============================================================
-- V112：订正存量报告 HTML 中被误渲染为“债券期限”的材料完整度
--
-- V111 已拆分字段，但历史报告 content_html 是生成时快照，仍可能包含
-- “债券期限</th><td>33 年</td>”这类错误文本。这里仅定点替换该单元格：
--   * 项目已维护 bond_term：使用真实债券期限文本；
--   * 未维护：显示“—”，不再把无法核实的完整度数字误作期限。
--
-- 幂等：仅匹配旧渲染器生成的“纯数字 + 空格 + 年”单元格；订正后的
-- 自然语言期限（如“20 年（含建设期 2 年）”或“30年”）不会再次匹配。
-- ============================================================

UPDATE biz_audit_report r
JOIN biz_project p ON p.id = r.project_id
SET r.content_html = REGEXP_REPLACE(
    r.content_html,
    '债券期限</th><td>[0-9]+([.][0-9]+)? 年</td>',
    CONCAT(
        '债券期限</th><td>',
        REPLACE(REPLACE(REPLACE(
            COALESCE(NULLIF(TRIM(p.bond_term), ''), '—'),
            '&', '&amp;'), '<', '&lt;'), '>', '&gt;'),
        '</td>'
    )
)
WHERE r.content_html REGEXP '债券期限</th><td>[0-9]+([.][0-9]+)? 年</td>';
