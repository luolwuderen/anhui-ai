package cn.com.css.biz.workflow.node;

import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.common.exception.BizException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowGenericNodeHandlersTest {

    private WorkflowNode node(Map<String, Object> config) {
        WorkflowNode node = new WorkflowNode();
        node.setName("测试节点");
        node.setConfig(config);
        return node;
    }

    @Test
    @DisplayName("模板节点替换双花括号和单花括号变量，未命中变量保留")
    void templateRendersVariables() {
        TemplateNodeHandler handler = new TemplateNodeHandler();
        Map<String, Object> input = Map.of("name", "债务项目", "code", "P-001");

        Map<String, Object> output = handler.handle(
                node(Map.of("template", "{{name}}（{code}）-{{missing}}")), input, Map.of());

        assertThat(output.get("text")).isEqualTo("债务项目（P-001）-{{missing}}");
        assertThat(output.get("content")).isEqualTo("债务项目（P-001）-{{missing}}");
        assertThat(output.get("textTruncated")).isEqualTo(false);
    }

    @Test
    @DisplayName("聚合器按来源顺序选择第一个非空值并记录来源")
    void aggregatorPicksFirstValue() {
        AggregatorNodeHandler handler = new AggregatorNodeHandler();
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("ruleConclusion", "");
        input.put("aiConclusion", "存在合规风险");
        input.put("expertConclusion", "通过");

        Map<String, Object> output = handler.handle(
                node(Map.of("sources", "ruleConclusion, aiConclusion ,expertConclusion")),
                input, Map.of());

        assertThat(output.get("aggregatedSource")).isEqualTo("aiConclusion");
        assertThat(output.get("aggregatedValue")).isEqualTo("存在合规风险");
        assertThat(output.get("value")).isEqualTo("存在合规风险");
        assertThat((Map<?, ?>) output.get("aggregated")).hasSize(2);
    }

    @Test
    @DisplayName("赋值节点支持来源字段、默认值并写入目标键")
    void assignerWritesBindings() {
        AssignerNodeHandler handler = new AssignerNodeHandler(new ObjectMapper());
        List<Map<String, Object>> bindings = List.of(
                Map.of("target", "summary", "source", "aiContent", "defaultValue", "无结论"),
                Map.of("target", "owner", "source", "missingOwner", "defaultValue", "财政审核组"));

        Map<String, Object> output = handler.handle(
                node(Map.of("bindings", bindings)),
                Map.of("aiContent", "依据不足"), Map.of());

        assertThat(output.get("summary")).isEqualTo("依据不足");
        assertThat(output.get("owner")).isEqualTo("财政审核组");
        List<?> assignedKeys = (List<?>) output.get("assignedKeys");
        assertThat(assignedKeys).hasSize(2);
        assertThat(assignedKeys.get(0)).isEqualTo("summary");
        assertThat(assignedKeys.get(1)).isEqualTo("owner");
    }

    @Test
    @DisplayName("赋值节点拒绝引擎保留键")
    void assignerRejectsReservedTarget() {
        AssignerNodeHandler handler = new AssignerNodeHandler(new ObjectMapper());
        Map<String, Object> config = Map.of("bindings", List.of(Map.of("target", "branches", "source", "x")));

        assertThatThrownBy(() -> handler.handle(node(config), Map.of(), Map.of()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("保留字段");
    }

    @Test
    @DisplayName("列表节点支持计数、首项和拼接")
    void listOperatorOperations() {
        ListOperatorNodeHandler handler = new ListOperatorNodeHandler();
        Map<String, Object> input = Map.of("items", List.of("a", "b", "c"));

        Map<String, Object> count = handler.handle(
                node(Map.of("operation", "count")), input, Map.of());
        assertThat(count.get("listResult")).isEqualTo(3);
        assertThat(count.get("listCount")).isEqualTo(3);

        Map<String, Object> first = handler.handle(
                node(Map.of("operation", "first")), input, Map.of());
        assertThat(first.get("listResult")).isEqualTo("a");

        Map<String, Object> join = handler.handle(
                node(Map.of("operation", "join", "separator", "|")), input, Map.of());
        assertThat(join.get("listResult")).isEqualTo("a|b|c");

        Map<String, Object> slice = handler.handle(
                node(Map.of("operation", "slice", "limit", 2)), input, Map.of());
        List<?> sliced = (List<?>) slice.get("listResult");
        assertThat(sliced).hasSize(2);
        assertThat(sliced.get(0)).isEqualTo("a");
        assertThat(sliced.get(1)).isEqualTo("b");
    }

    @Test
    @DisplayName("列表节点来源不是数组时抛出明确异常")
    void listOperatorRejectsNonList() {
        ListOperatorNodeHandler handler = new ListOperatorNodeHandler();
        WorkflowNode node = node(Map.of("operation", "count", "sourceKey", "data"));

        assertThatThrownBy(() -> handler.handle(node, Map.of("data", "not-list"), Map.of()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不是数组");
    }
}
