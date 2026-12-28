package cn.com.css.biz.workflow.trigger;

import cn.com.css.biz.dto.ExecutedRuleResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WorkflowRuleOutputExtractorTest {

    @Test
    @DisplayName("提取内部规则节点输出的规则结果")
    void extractInternalRules() {
        Map<String, Object> output = Map.of(
                "projectId", 15,
                "rules", List.of(
                        Map.of("ruleId", 4, "code", "R-2026-063", "name", "名称一致性",
                                "conclusion", "INSUFFICIENT", "message", "缺少指标 IMPL-A01",
                                "missingVariables", List.of("IMPL-A01@SFA")),
                        Map.of("ruleId", 8, "code", "R-2026-018", "name", "覆盖倍数",
                                "conclusion", "PASS", "message", "校验通过")
                )
        );

        List<ExecutedRuleResult> rules = WorkflowRuleOutputExtractor.extract(output, 15L);

        assertThat(rules).hasSize(2);
        assertThat(rules.get(0).ruleId()).isEqualTo(4L);
        assertThat(rules.get(0).ruleCode()).isEqualTo("R-2026-063");
        assertThat(rules.get(0).basis()).isEqualTo("缺少指标 IMPL-A01");
        assertThat(rules.get(0).missingVariables()).containsExactly("IMPL-A01@SFA");
        assertThat(rules.get(1).conclusion()).isEqualTo("PASS");
    }

    @Test
    @DisplayName("提取 Dify 节点 items 中的规则、维度和审核标准")
    void extractDifyItems() {
        Map<String, Object> output = Map.of(
                "difyOutput", Map.of(
                        "items", List.of(Map.of(
                                "ruleId", 2,
                                "ruleCode", "R-2026-062",
                                "ruleName", "同文一致性",
                                "dimensionL1", "文本内一致性",
                                "reviewStandard", "关键要素一致",
                                "conclusion", "PASS",
                                "riskLevel", "LOW",
                                "basis", "材料相互印证"
                        ))
                )
        );

        List<ExecutedRuleResult> rules = WorkflowRuleOutputExtractor.extract(output, 15L);

        assertThat(rules).hasSize(1);
        ExecutedRuleResult rule = rules.get(0);
        assertThat(rule.dimension()).isEqualTo("文本内一致性");
        assertThat(rule.ruleDesc()).isEqualTo("关键要素一致");
        assertThat(rule.basis()).isEqualTo("材料相互印证");
        assertThat(rule.riskLevel()).isEqualTo("LOW");
    }

    @Test
    @DisplayName("解析 Dify Code 节点序列化的 items_json 字符串")
    void extractItemsJsonString() {
        Map<String, Object> output = Map.of(
                "conclusion", "FAIL",
                "items_json", """
                        [{"ruleCode":"R-2026-110","ruleName":"材料内容完整","conclusion":"FAIL",
                          "riskLevel":"HIGH","basis":"缺少资产权属内容","ruleId":41}]
                        """
        );

        List<ExecutedRuleResult> rules = WorkflowRuleOutputExtractor.extract(output, 15L);

        assertThat(rules).hasSize(1);
        assertThat(rules.get(0).ruleCode()).isEqualTo("R-2026-110");
        assertThat(rules.get(0).ruleId()).isEqualTo(41L);
        assertThat(rules.get(0).conclusion()).isEqualTo("FAIL");
        assertThat(rules.get(0).basis()).contains("资产权属");
    }

    @Test
    @DisplayName("解析 report_json 字符串内的 items 数组")
    void extractReportJsonString() {
        Map<String, Object> output = Map.of(
                "report_json", """
                        {"conclusion":"PASS","items":[{"code":"R-2026-063","status":"PASS"}]}
                        """
        );

        List<ExecutedRuleResult> rules = WorkflowRuleOutputExtractor.extract(output, 15L);

        assertThat(rules).hasSize(1);
        assertThat(rules.get(0).ruleCode()).isEqualTo("R-2026-063");
        assertThat(rules.get(0).conclusion()).isEqualTo("PASS");
    }

    @Test
    @DisplayName("按项目 ID 从 projects 数组选择规则")
    void extractProjectRules() {
        Map<String, Object> output = Map.of(
                "projects", List.of(
                        Map.of("projectId", 11, "status", "PASS",
                                "rules", List.of(Map.of("code", "R-1", "conclusion", "PASS"))),
                        Map.of("projectId", 15, "status", "INSUFFICIENT",
                                "rules", List.of(Map.of("code", "R-2", "conclusion", "INSUFFICIENT")))
                )
        );

        List<ExecutedRuleResult> rules = WorkflowRuleOutputExtractor.extract(output, 15L);

        assertThat(rules).hasSize(1);
        assertThat(rules.get(0).ruleCode()).isEqualTo("R-2");
    }

    @Test
    @DisplayName("无规则字段返回 null，空规则数组返回空集合")
    void distinguishMissingAndEmptyRules() {
        assertThat(WorkflowRuleOutputExtractor.extract(Map.of("conclusion", "PASS"), 15L)).isNull();
        assertThat(WorkflowRuleOutputExtractor.extract(Map.of("rules", List.of()), 15L)).isEmpty();
    }
}
