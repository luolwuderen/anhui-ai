-- ============================================================
-- V52 模型通道与置信度配置（T10-05 收尾）：置信度阈值分场景运行时可配置
-- 说明：将原写死在 yml 的全局置信度阈值拆为按场景参数，落入 sys_param，
--       由系统参数页（param.vue）开放编辑；脚本可重复执行。
-- ============================================================

-- 1. 注册参数分类「AI 模型」（param_category 字典项，按 type_code + code 判重）
INSERT INTO sys_dict_item (type_code, code, name, sort, status, remark)
SELECT 'param_category', 'AI', 'AI 模型', 4, 1, 'purple'
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE type_code = 'param_category' AND code = 'AI');

-- 2. 置信度阈值分场景参数（DECIMAL，服务层读取时夹取到 [0,1]）
INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark) VALUES
('ai.confidence.doc_classify', '文档分类置信度阈值', '0.75', '0.75', 'DECIMAL', 'AI', '文档分类模型返回置信度低于此值时转人工确认材料类型'),
('ai.confidence.sensitive', '敏感词扫描置信度阈值', '0.75', '0.75', 'DECIMAL', 'AI', '敏感词语义命中置信度低于此值时转人工复核'),
('ai.confidence.multimodal', '多模态识别置信度阈值', '0.75', '0.75', 'DECIMAL', 'AI', '多模态图表页字段识别置信度低于此值时转人工核对'),
('ai.confidence.similarity', '文本相似度阈值', '0.82', '0.82', 'DECIMAL', 'AI', '文本相似度匹配截断阈值，低于此值视为不相似');
