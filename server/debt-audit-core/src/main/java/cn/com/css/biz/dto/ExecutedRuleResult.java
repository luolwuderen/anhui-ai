package cn.com.css.biz.dto;

import java.util.List;

/**
 * 流程节点实际执行的规则结果，用于生成人工复核项。
 *
 * <p>字段来自工作流/Dify 输出；缺失的规则元数据由审核项工厂回查规则库补齐。
 */
public record ExecutedRuleResult(
        Long ruleId,
        String ruleCode,
        String ruleName,
        String dimension,
        String ruleDesc,
        String conclusion,
        String riskLevel,
        String basis,
        String summary,
        List<String> missingVariables,
        String locationFile,
        String locationField) {

    public ExecutedRuleResult {
        missingVariables = missingVariables == null ? List.of() : List.copyOf(missingVariables);
    }
}
