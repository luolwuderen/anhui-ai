package cn.com.css.biz.workflow.dsl;

import cn.com.css.biz.rule.RuleExpressionEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WorkflowDslValidatorTest {

    private WorkflowDslValidator validator;

    @BeforeEach
    void setUp() {
        validator = new WorkflowDslValidator(new RuleExpressionEngine());
    }

    @Test
    @DisplayName("标准审核流程 DSL 校验通过，并返回拓扑顺序")
    void standardFlowPasses() {
        WorkflowDefinition definition = definition(
                List.of(node("s1", WorkflowNodeTypes.INPUT), node("s2", WorkflowNodeTypes.FORMAT),
                        node("s3", WorkflowNodeTypes.EXTRACT), node("s4", WorkflowNodeTypes.RULE),
                        node("s5", WorkflowNodeTypes.AI), node("s6", WorkflowNodeTypes.AGG),
                        node("s7", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("s1", "s2"), edge("s2", "s3"), edge("s3", "s4"), edge("s3", "s5"),
                        edge("s4", "s6"), edge("s5", "s6"), edge("s6", "s7")));

        WorkflowValidation validation = validator.validate(definition, null, null);

        assertThat(validation.isValid()).isTrue();
        assertThat(validation.getNodeCount()).isEqualTo(7);
        assertThat(validation.getEdgeCount()).isEqualTo(7);
        assertThat(validation.getTopologicalOrder()).containsExactly("s1", "s2", "s3", "s4", "s5", "s6", "s7");
    }

    @Test
    @DisplayName("节点 ID 重复被拦截")
    void duplicateNodeIdRejected() {
        WorkflowDefinition definition = definition(
                List.of(node("s1", WorkflowNodeTypes.INPUT), node("s1", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("s1", "s1")));

        WorkflowValidation validation = validator.validate(definition, null, null);

        assertThat(validation.isValid()).isFalse();
        assertThat(codes(validation)).contains("DSL_NODE_ID_DUPLICATE");
    }

    @Test
    @DisplayName("环路被拦截")
    void cycleRejected() {
        WorkflowDefinition definition = definition(
                List.of(node("y1", WorkflowNodeTypes.INPUT), node("y2", WorkflowNodeTypes.AI),
                        node("y3", WorkflowNodeTypes.AGG), node("y4", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("y1", "y2"), edge("y2", "y3"), edge("y3", "y2"), edge("y3", "y4")));

        WorkflowValidation validation = validator.validate(definition, null, null);

        assertThat(validation.isValid()).isFalse();
        assertThat(codes(validation)).contains("DSL_CYCLE");
    }

    @Test
    @DisplayName("条件分支：条件表达式、默认分支与多分支校验")
    void conditionRulesValidated() {
        WorkflowDefinition definition = definition(
                List.of(node("c1", WorkflowNodeTypes.INPUT), node("c2", WorkflowNodeTypes.COND),
                        node("c3", WorkflowNodeTypes.AI), node("c4", WorkflowNodeTypes.EXPERT),
                        node("c5", WorkflowNodeTypes.AGG), node("c6", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("c1", "c2"), edge("c2", "c3", "flag == true"), edge("c2", "c4"),
                        edge("c3", "c5"), edge("c4", "c5"), edge("c5", "c6")));
        assertThat(validator.validate(definition, null, null).isValid()).isTrue();

        definition.getEdges().get(2).setCondition("");
        definition.getEdges().get(1).setCondition("");
        WorkflowValidation noCondition = validator.validate(definition, null, null);
        assertThat(codes(noCondition)).contains("DSL_COND_NO_CONDITION", "DSL_COND_MULTIPLE_DEFAULT");

        definition.getEdges().get(1).setCondition("1 +");
        WorkflowValidation invalidExpression = validator.validate(definition, null, null);
        assertThat(codes(invalidExpression)).contains("DSL_COND_EXPRESSION");
    }

    @Test
    @DisplayName("并行分支必须有共同汇聚节点")
    void forkRequiresCommonJoin() {
        WorkflowDefinition definition = definition(
                List.of(node("f1", WorkflowNodeTypes.INPUT), node("f2", WorkflowNodeTypes.FORK),
                        node("f3", WorkflowNodeTypes.AI), node("f4", WorkflowNodeTypes.EXPERT),
                        node("f5", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("f1", "f2"), edge("f2", "f3"), edge("f2", "f4"),
                        edge("f3", "f5"), edge("f4", "f5")));

        WorkflowValidation validation = validator.validate(definition, null, null);

        assertThat(validation.isValid()).isFalse();
        assertThat(codes(validation)).contains("DSL_FORK_JOIN_MISSING");
    }

    @Test
    @DisplayName("子流程引用缺失与不存在被拦截")
    void subflowRulesValidated() {
        WorkflowNode subflow = node("p2", WorkflowNodeTypes.SUBFLOW);
        WorkflowDefinition definition = definition(
                List.of(node("p1", WorkflowNodeTypes.INPUT), subflow, node("p3", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("p1", "p2"), edge("p2", "p3")));

        assertThat(codes(validator.validate(definition, null, null))).contains("DSL_SUBFLOW_CONFIG_MISSING");

        subflow.setConfig(Map.of("workflowId", 42));
        assertThat(codes(validator.validate(definition, null, null))).doesNotContain("DSL_SUBFLOW_CONFIG_MISSING");

        WorkflowLookup emptyLookup = id -> null;
        assertThat(codes(validator.validate(definition, null, emptyLookup))).contains("DSL_SUBFLOW_NOT_FOUND");

        WorkflowDefinition child = definition(
                List.of(node("d1", WorkflowNodeTypes.INPUT), node("d2", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("d1", "d2")));
        WorkflowLookup lookup = id -> child;
        assertThat(validator.validate(definition, null, lookup).isValid()).isTrue();

        assertThat(codes(validator.validate(definition, 42L, lookup))).contains("DSL_SUBFLOW_CYCLE");
    }

    @Test
    @DisplayName("失败策略与入口节点类型校验")
    void failStrategyAndStartTypeValidated() {
        WorkflowDefinition definition = definition(
                List.of(node("w1", WorkflowNodeTypes.FORMAT), node("w2", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("w1", "w2")));
        definition.setFailStrategy("UNKNOWN");

        WorkflowValidation validation = validator.validate(definition, null, null);

        assertThat(codes(validation)).contains("DSL_FAIL_STRATEGY", "DSL_START_TYPE");
    }

    private WorkflowDefinition definition(List<WorkflowNode> nodes, List<WorkflowEdge> edges) {
        WorkflowDefinition definition = new WorkflowDefinition();
        definition.setName("测试流程");
        definition.setFailStrategy("ABORT");
        definition.setNodes(new ArrayList<>(nodes));
        definition.setEdges(new ArrayList<>(edges));
        return definition;
    }

    private WorkflowNode node(String id, String type) {
        WorkflowNode node = new WorkflowNode();
        node.setId(id);
        node.setType(type);
        node.setName(id);
        node.setConfig(Map.of());
        return node;
    }

    private WorkflowEdge edge(String from, String to) {
        return edge(from, to, null);
    }

    private WorkflowEdge edge(String from, String to, String condition) {
        WorkflowEdge edge = new WorkflowEdge();
        edge.setFrom(from);
        edge.setTo(to);
        edge.setCondition(condition);
        return edge;
    }

    private List<String> codes(WorkflowValidation validation) {
        return validation.getIssues().stream().map(WorkflowIssue::getCode).toList();
    }
}
