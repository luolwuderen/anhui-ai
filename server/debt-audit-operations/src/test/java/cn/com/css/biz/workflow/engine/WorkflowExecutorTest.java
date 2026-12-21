package cn.com.css.biz.workflow.engine;

import cn.com.css.biz.rule.RuleExpressionEngine;
import cn.com.css.biz.workflow.dsl.WorkflowDefinition;
import cn.com.css.biz.workflow.dsl.WorkflowEdge;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.common.exception.BizException;
import cn.com.css.common.tenant.TenantContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowExecutorTest {

    @Test
    @DisplayName("线性流程按顺序执行并透传入参")
    void linearFlowExecutes() {
        TestHandler handler = new TestHandler();
        WorkflowExecutor executor = executor(handler);
        WorkflowDefinition definition = definition("线性流程", "ABORT",
                List.of(node("a1", WorkflowNodeTypes.INPUT), node("a2", WorkflowNodeTypes.FORMAT),
                        node("a3", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("a1", "a2"), edge("a2", "a3")));

        WorkflowRunResult result = executor.execute(definition, Map.of("projectId", 100L));

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(result.getTrace()).hasSize(3);
        assertThat(result.getOutput()).containsEntry("projectId", 100L)
                .containsEntry("nodeId", "a3");
        assertThat(handler.calls).containsEntry("a1", 1).containsEntry("a2", 1).containsEntry("a3", 1);
    }

    @Test
    @DisplayName("条件分支仅执行命中分支，未命中分支标记跳过")
    void conditionRoutesExclusiveBranch() {
        TestHandler handler = new TestHandler();
        WorkflowExecutor executor = executor(handler);
        WorkflowDefinition definition = definition("条件流程", "ABORT",
                List.of(node("c1", WorkflowNodeTypes.INPUT), node("c2", WorkflowNodeTypes.COND),
                        node("c3", WorkflowNodeTypes.AI), node("c4", WorkflowNodeTypes.EXPERT),
                        node("c5", WorkflowNodeTypes.AGG), node("c6", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("c1", "c2"), edge("c2", "c3", "flag == true"), edge("c2", "c4"),
                        edge("c3", "c5"), edge("c4", "c5"), edge("c5", "c6")));

        WorkflowRunResult matched = executor.execute(definition, Map.of("flag", true));
        assertThat(matched.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(handler.calls).containsKey("c3").doesNotContainKey("c4");
        assertThat(traceOf(matched, "c4").getStatus()).isEqualTo(NodeTrace.SKIPPED);
        assertThat(matched.getOutput()).containsEntry("branchCount", 1);

        handler.calls.clear();
        WorkflowRunResult unmatched = executor.execute(definition, Map.of("flag", false));
        assertThat(unmatched.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(handler.calls).containsKey("c4").doesNotContainKey("c3");
        assertThat(traceOf(unmatched, "c3").getStatus()).isEqualTo(NodeTrace.SKIPPED);
    }

    @Test
    @DisplayName("条件变量缺失时按默认分支路由")
    void missingConditionVariableUsesDefaultBranch() {
        TestHandler handler = new TestHandler();
        WorkflowExecutor executor = executor(handler);
        WorkflowDefinition definition = definition("缺省分支流程", "ABORT",
                List.of(node("m1", WorkflowNodeTypes.INPUT), node("m2", WorkflowNodeTypes.COND),
                        node("m3", WorkflowNodeTypes.AI), node("m4", WorkflowNodeTypes.EXPERT),
                        node("m5", WorkflowNodeTypes.AGG), node("m6", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("m1", "m2"), edge("m2", "m3", "missing == 1"), edge("m2", "m4"),
                        edge("m3", "m5"), edge("m4", "m5"), edge("m5", "m6")));

        WorkflowRunResult result = executor.execute(definition, Map.of());

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(handler.calls).containsKey("m4").doesNotContainKey("m3");
    }

    @Test
    @DisplayName("并行分支同时调度并汇聚")
    void forkBranchesRunAndJoin() {
        TestHandler handler = new TestHandler();
        handler.delays.put("f3", 40L);
        handler.delays.put("f4", 40L);
        handler.delays.put("f5", 40L);
        WorkflowExecutor executor = executor(handler);
        WorkflowDefinition definition = definition("并行流程", "ABORT",
                List.of(node("f1", WorkflowNodeTypes.INPUT), node("f2", WorkflowNodeTypes.FORK),
                        node("f3", WorkflowNodeTypes.AI), node("f4", WorkflowNodeTypes.EXPERT),
                        node("f5", WorkflowNodeTypes.RULE), node("f6", WorkflowNodeTypes.AGG),
                        node("f7", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("f1", "f2"), edge("f2", "f3"), edge("f2", "f4"), edge("f2", "f5"),
                        edge("f3", "f6"), edge("f4", "f6"), edge("f5", "f6"), edge("f6", "f7")));

        WorkflowRunResult result = executor.execute(definition, Map.of("batch", "2026年第4批次"));

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(handler.calls).containsEntry("f3", 1).containsEntry("f4", 1).containsEntry("f5", 1);
        assertThat(result.getOutput()).containsEntry("branchCount", 3);
        assertThat(traceOf(result, "f6").getInput()).containsKey("branches");
    }

    @Test
    @DisplayName("失败策略 ABORT：终止流程并跳过下游")
    void abortStrategyStopsFlow() {
        TestHandler handler = new TestHandler();
        handler.alwaysFail.add("x2");
        WorkflowExecutor executor = executor(handler);
        WorkflowDefinition definition = definition("终止流程", "ABORT",
                List.of(node("x1", WorkflowNodeTypes.INPUT), node("x2", WorkflowNodeTypes.AI),
                        node("x3", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("x1", "x2"), edge("x2", "x3")));

        WorkflowRunResult result = executor.execute(definition, Map.of());

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.FAILED);
        assertThat(traceOf(result, "x2").getStatus()).isEqualTo(NodeTrace.FAILED);
        assertThat(traceOf(result, "x3").getStatus()).isEqualTo(NodeTrace.SKIPPED);
        assertThat(handler.calls).doesNotContainKey("x3");
    }

    @Test
    @DisplayName("失败策略 CONTINUE：记录失败后继续执行，结果为部分成功")
    void continueStrategyKeepsGoing() {
        TestHandler handler = new TestHandler();
        handler.alwaysFail.add("x2");
        WorkflowExecutor executor = executor(handler);
        WorkflowDefinition definition = definition("继续流程", "CONTINUE",
                List.of(node("x1", WorkflowNodeTypes.INPUT), node("x2", WorkflowNodeTypes.AI),
                        node("x3", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("x1", "x2"), edge("x2", "x3")));

        WorkflowRunResult result = executor.execute(definition, Map.of());

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.PARTIAL);
        assertThat(traceOf(result, "x2").getStatus()).isEqualTo(NodeTrace.FAILED);
        assertThat(traceOf(result, "x3").getStatus()).isEqualTo(NodeTrace.SUCCESS);
    }

    @Test
    @DisplayName("失败策略 RETRY：重试成功后记录尝试次数")
    void retryStrategySucceedsAfterFailure() {
        TestHandler handler = new TestHandler();
        handler.failOnce.add("x2");
        WorkflowExecutor executor = executor(handler);
        WorkflowNode x2 = node("x2", WorkflowNodeTypes.AI);
        x2.setFailStrategy("RETRY");
        x2.setConfig(Map.of("maxRetries", 2));
        WorkflowDefinition definition = definition("重试流程", "RETRY",
                List.of(node("x1", WorkflowNodeTypes.INPUT), x2, node("x3", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("x1", "x2"), edge("x2", "x3")));

        WorkflowRunResult result = executor.execute(definition, Map.of());

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        NodeTrace trace = traceOf(result, "x2");
        assertThat(trace.getStatus()).isEqualTo(NodeTrace.SUCCESS);
        assertThat(trace.getAttempts()).isEqualTo(2);
    }

    @Test
    @DisplayName("子流程递归执行并返回子流程状态")
    void subflowExecutesRecursively() {
        TestHandler handler = new TestHandler();
        WorkflowExecutor executor = executor(handler);
        WorkflowDefinition child = definition("子流程", "ABORT",
                List.of(node("d1", WorkflowNodeTypes.INPUT), node("d2", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("d1", "d2")));
        WorkflowNode subflow = node("s2", WorkflowNodeTypes.SUBFLOW);
        subflow.setConfig(Map.of("workflowId", 99));
        WorkflowDefinition definition = definition("父流程", "ABORT",
                List.of(node("s1", WorkflowNodeTypes.INPUT), subflow, node("s3", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("s1", "s2"), edge("s2", "s3")));

        WorkflowRunResult result = executor.execute(definition, Map.of("projectId", 7L),
                id -> id == 99L ? child : null, 1L);

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(traceOf(result, "s2").getOutput()).containsEntry("subFlowStatus", "SUCCESS");
        assertThat(result.getOutput()).containsEntry("projectId", 7L);
    }

    @Test
    @DisplayName("断点调试在目标节点前暂停，继续执行后完成流程")
    void debugRunPausesAtBreakpointAndResumes() {
        TestHandler handler = new TestHandler();
        WorkflowExecutor executor = executor(handler);
        WorkflowDefinition definition = definition("断点流程", "ABORT",
                List.of(node("d1", WorkflowNodeTypes.INPUT), node("d2", WorkflowNodeTypes.AI),
                        node("d3", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("d1", "d2"), edge("d2", "d3")));

        WorkflowRunResult paused = executor.debugExecute(definition, Map.of("projectId", 1L),
                null, null, Set.of("d3"));

        assertThat(paused.getStatus()).isEqualTo(WorkflowRunResult.PAUSED);
        assertThat(paused.isPaused()).isTrue();
        assertThat(paused.getPendingNodeId()).isEqualTo("d3");
        assertThat(paused.getState()).isNotNull();
        assertThat(handler.calls).containsEntry("d1", 1).containsEntry("d2", 1)
                .doesNotContainKey("d3");
        assertThat(paused.getTrace()).hasSize(2);
        assertThat(paused.getTrace()).allSatisfy(trace ->
                assertThat(trace.getLogs()).isNotEmpty());

        WorkflowRunResult resumed = executor.debugResume(definition, Map.of("projectId", 1L),
                null, null, paused.getState(), Set.of());

        assertThat(resumed.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(resumed.getTrace()).hasSize(3);
        assertThat(handler.calls).containsEntry("d3", 1);
        assertThat(resumed.getOutput()).containsEntry("nodeId", "d3");
    }

    @Test
    @DisplayName("单节点调试按模拟入参执行条件节点并返回命中出线")
    void debugNodeRoutesConditionWithMockInput() {
        TestHandler handler = new TestHandler();
        WorkflowExecutor executor = executor(handler);
        WorkflowDefinition definition = definition("单节点流程", "ABORT",
                List.of(node("e1", WorkflowNodeTypes.INPUT), node("e2", WorkflowNodeTypes.COND),
                        node("e3", WorkflowNodeTypes.AI), node("e4", WorkflowNodeTypes.EXPERT)),
                List.of(edge("e1", "e2"), edge("e2", "e3", "flag == true"), edge("e2", "e4")));

        NodeDebugResult result = executor.debugNode(definition, "e2", Map.of("flag", true), null, null);

        assertThat(result.getTrace().getNodeId()).isEqualTo("e2");
        assertThat(result.getTrace().getStatus()).isEqualTo(NodeTrace.SUCCESS);
        assertThat(result.getRoutedEdges()).containsExactly("e2->e3");
        assertThat(result.getOutput()).containsEntry("flag", true);
        assertThat(result.getTrace().getLogs()).anySatisfy(log ->
                assertThat(log.getMessage()).contains("分支"));
        assertThat(handler.calls).isEmpty();
    }

    @Test
    @DisplayName("并行子流程内联执行，不占用线程池，不会嵌套死锁")
    @Timeout(20)
    void nestedSubflowsDoNotDeadlock() {
        TestHandler handler = new TestHandler();
        WorkflowExecutor executor = executor(handler);
        WorkflowDefinition child = definition("子流程", "ABORT",
                List.of(node("d1", WorkflowNodeTypes.INPUT), node("d2", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("d1", "d2")));

        List<WorkflowNode> nodes = new ArrayList<>();
        List<WorkflowEdge> edges = new ArrayList<>();
        nodes.add(node("p1", WorkflowNodeTypes.INPUT));
        nodes.add(node("p2", WorkflowNodeTypes.FORK));
        nodes.add(node("p3", WorkflowNodeTypes.AGG));
        nodes.add(node("p4", WorkflowNodeTypes.OUTPUT));
        edges.add(edge("p1", "p2"));
        // 并行度高于线程池线程数（8），旧实现在此会因嵌套提交永久等待
        for (int i = 0; i < 12; i++) {
            WorkflowNode subflow = node("s" + i, WorkflowNodeTypes.SUBFLOW);
            subflow.setConfig(Map.of("workflowId", 90 + i));
            nodes.add(subflow);
            edges.add(edge("p2", "s" + i));
            edges.add(edge("s" + i, "p3"));
        }
        edges.add(edge("p3", "p4"));
        WorkflowDefinition parent = definition("并行子流程", "ABORT", nodes, edges);

        WorkflowRunResult result = executor.execute(parent, Map.of(),
                id -> id >= 90 && id < 102 ? child : null, 1L);

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(result.getTrace()).hasSize(16);
        assertThat(result.getOutput()).containsEntry("nodeId", "p4");
    }

    @Test
    @DisplayName("节点执行超时后取消剩余节点并终止运行")
    @Timeout(20)
    void nodeTimeoutCancelsRun() {
        TestHandler handler = new TestHandler();
        handler.delays.put("t3", 5_000L);
        WorkflowExecutor executor = new WorkflowExecutor(
                new RuleExpressionEngine(), List.of(handler), 200L);
        WorkflowDefinition definition = definition("超时流程", "ABORT",
                List.of(node("t1", WorkflowNodeTypes.INPUT), node("t2", WorkflowNodeTypes.FORK),
                        node("t3", WorkflowNodeTypes.AI), node("t4", WorkflowNodeTypes.RULE),
                        node("t5", WorkflowNodeTypes.AGG), node("t6", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("t1", "t2"), edge("t2", "t3"), edge("t2", "t4"),
                        edge("t3", "t5"), edge("t4", "t5"), edge("t5", "t6")));

        long startedAt = System.currentTimeMillis();
        assertThatThrownBy(() -> executor.execute(definition, Map.of()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("超时");

        assertThat(System.currentTimeMillis() - startedAt).isLessThan(4_000L);
    }

    @Test
    @DisplayName("线程池任务继承提交时的租户上下文")
    void poolTaskKeepsTenantContext() {
        TestHandler handler = new TestHandler();
        WorkflowExecutor executor = executor(handler);
        WorkflowDefinition definition = definition("租户流程", "ABORT",
                List.of(node("g1", WorkflowNodeTypes.INPUT), node("g2", WorkflowNodeTypes.FORMAT),
                        node("g3", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("g1", "g2"), edge("g2", "g3")));

        TenantContext.set(2L);
        try {
            WorkflowRunResult result = executor.execute(definition, Map.of());
            assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        } finally {
            TenantContext.clear();
        }

        assertThat(handler.tenantIds).isNotEmpty().allSatisfy(id -> assertThat(id).isEqualTo(2L));
    }

    @Test
    @DisplayName("线程池任务继承提交时的登录态，供节点按发起人权限访问项目级资源")
    void poolTaskKeepsAuthentication() {
        TestHandler handler = new TestHandler();
        WorkflowExecutor executor = executor(handler);
        WorkflowDefinition definition = definition("登录态流程", "ABORT",
                List.of(node("c1", WorkflowNodeTypes.INPUT), node("c2", WorkflowNodeTypes.OUTPUT)),
                List.of(edge("c1", "c2")));
        cn.com.css.auth.LoginUser user = new cn.com.css.auth.LoginUser(9L, "auditor", "李四", 1L,
                new ArrayList<>(List.of("AUDITOR")), new ArrayList<>());
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        user, null, List.of()));
        try {
            assertThat(executor.execute(definition, Map.of()).getStatus())
                    .isEqualTo(WorkflowRunResult.SUCCESS);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }

        assertThat(handler.usernames).isNotEmpty().allSatisfy(name -> assertThat(name).isEqualTo("auditor"));
    }

    private WorkflowExecutor executor(TestHandler handler) {        return new WorkflowExecutor(new RuleExpressionEngine(), List.of(handler));
    }

    private WorkflowDefinition definition(String name, String failStrategy,
                                          List<WorkflowNode> nodes, List<WorkflowEdge> edges) {
        WorkflowDefinition definition = new WorkflowDefinition();
        definition.setName(name);
        definition.setFailStrategy(failStrategy);
        definition.setNodes(new ArrayList<>(nodes));
        definition.setEdges(new ArrayList<>(edges));
        return definition;
    }

    private WorkflowNode node(String id, String type) {
        WorkflowNode node = new WorkflowNode();
        node.setId(id);
        node.setType(type);
        node.setName(id);
        node.setConfig(new LinkedHashMap<>());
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

    private NodeTrace traceOf(WorkflowRunResult result, String nodeId) {
        return result.getTrace().stream()
                .filter(trace -> nodeId.equals(trace.getNodeId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("未找到节点追踪：" + nodeId));
    }

    private static final class TestHandler implements WorkflowNodeHandler {

        private final Map<String, Integer> calls = new ConcurrentHashMap<>();
        private final Set<String> alwaysFail = ConcurrentHashMap.newKeySet();
        private final Set<String> failOnce = ConcurrentHashMap.newKeySet();
        private final Map<String, Long> delays = new ConcurrentHashMap<>();
        private final List<Long> tenantIds = new java.util.concurrent.CopyOnWriteArrayList<>();
        private final List<String> usernames = new java.util.concurrent.CopyOnWriteArrayList<>();

        @Override
        public Set<String> types() {
            return WorkflowNodeTypes.BUSINESS;
        }

        @Override
        public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input,
                                          Map<String, Object> context) {
            calls.merge(node.getId(), 1, Integer::sum);
            tenantIds.add(TenantContext.get());
            cn.com.css.auth.LoginUser user = cn.com.css.auth.CurrentUserHolder.getOrNull();
            usernames.add(user == null ? null : user.getUsername());
            Long delay = delays.get(node.getId());
            if (delay != null) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            if (alwaysFail.contains(node.getId()) || failOnce.remove(node.getId())) {
                throw new BizException("模拟节点失败：" + node.getId());
            }
            Map<String, Object> output = new LinkedHashMap<>(input);
            output.put("nodeId", node.getId());
            if (WorkflowNodeTypes.AGG.equals(node.getType())) {
                Object branches = input.get("branches");
                output.put("branchCount", branches instanceof List<?> list ? list.size() : 0);
            }
            return output;
        }
    }
}
