-- ============================================================
-- V81 置信度策略权重参数
-- 背景：工作流「模型与置信度配置」需展示并保存三项加权权重（合计 1.00），
--       原仅有序化阈值参数，缺少权重参数。
-- 幂等：INSERT IGNORE 依赖 uk(tenant_id, param_key)。
-- ============================================================

INSERT IGNORE INTO sys_param (param_key, param_name, param_value, default_value, param_type, category, remark, tenant_id) VALUES
('ai.confidence.weight_model', '模型自评权重', '0.20', '0.20', 'DECIMAL', 'AI',
 'AI 结论置信度加权：模型输出时自报的把握程度占比', 1),
('ai.confidence.weight_consistency', '原文一致性权重', '0.60', '0.60', 'DECIMAL', 'AI',
 'AI 结论置信度加权：结论与材料原文、政策条款语义一致性占比', 1),
('ai.confidence.weight_format', '格式与规则校验权重', '0.20', '0.20', 'DECIMAL', 'AI',
 'AI 结论置信度加权：格式规范、印章、字段规则等确定性校验通过率占比', 1);
