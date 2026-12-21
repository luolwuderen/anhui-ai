-- ============================================================
-- V11 文档解析演示日志回填
-- V10 中的日志插入按项目ID关联项目编码，导致演示日志为空；
-- 此处按项目编码正确关联，保持可重复执行。
-- ============================================================

INSERT INTO biz_parse_log (parse_task_id, level, content, create_time)
SELECT t.id, d.level, d.content, d.create_time
FROM biz_parse_task t
JOIN biz_project p ON p.id = t.project_id
JOIN (
    SELECT '3401002026001' AS code, '项目实施方案.pdf' AS file_name, 'INFO' AS level, '开始解析，路由 PDF 文本层，共 42 页' AS content, '2026-11-12 14:02:00' AS create_time
    UNION ALL SELECT '3401002026001', '项目实施方案.pdf', 'OK', '版面解析完成：标题 4 级、段落 286 个、表格 8 张', '2026-11-12 14:02:12'
    UNION ALL SELECT '3401002026001', '项目实施方案.pdf', 'OK', '解析完成：文本块 318 个，已生成知识库片段', '2026-11-12 14:02:18'
    UNION ALL SELECT '3401002026001', '法律意见书.pdf', 'WARN', '扫描件置信度 0.93，第 6 页存在轻微倾斜，已自动校正', '2026-11-12 14:03:10'
    UNION ALL SELECT '3401002026001', '法律意见书.pdf', 'OK', '印章检测完成：检测到印章 3 处，章内单位名称匹配通过', '2026-11-12 14:03:28'
    UNION ALL SELECT '3401002026002', '用地预审意见（扫描件）.pdf', 'ERROR', '第 3-4 页图像损坏，OCR 识别失败', '2026-11-12 14:05:29'
    UNION ALL SELECT '3401002026002', '用地预审意见（扫描件）.pdf', 'INFO', '已转入失败队列，可点击重试解析', '2026-11-12 14:05:29'
    UNION ALL SELECT '3401002026003', '环评批复.pdf', 'INFO', '开始解析，路由扫描件 OCR，共 12 页', '2026-11-12 14:09:00'
    UNION ALL SELECT '3401002026003', '环评批复.pdf', 'INFO', 'OCR 识别进行中：已完成 7/12 页，平均置信度 0.91', '2026-11-12 14:09:20'
) d ON d.code = p.project_code AND d.file_name = t.file_name
WHERE NOT EXISTS (
    SELECT 1 FROM biz_parse_log l WHERE l.parse_task_id = t.id AND l.content = d.content
);
