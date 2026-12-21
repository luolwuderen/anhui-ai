package cn.com.css.biz.workflow.engine;

import cn.com.css.biz.rule.RuleExpressionEngine;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowStep;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 有序步骤执行引擎：顺序合并上下文、启用条件、依赖键、失败策略与聚合分支注入。
 */
class WorkflowStepExecutionTest {

    @Test
    @DisplayName("顺序执行：前序输出合并入上下文供后续步骤使用")
    void executesStepsInOrderAndMergesContext() {
        WorkflowExecutor executor = executor(
                new FakeHandler("input", Set.of(), Set.of("files"), Map.of("files", List.of("a.pdf"))),
                new FakeHandler("parse", Set.of("files"), Set.of("text"), Map.of("text", "正文")));

        WorkflowRunResult result = executor.executeSteps(
                List.of(step("parse", 20), step("input", 10)), Map.of("projectId", 1), "run-1");

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(result.getOutput()).containsEntry("projectId", 1);
        assertThat(result.getOutput()).containsEntry("text", "正文");
        assertThat(result.getStepTrace()).extracting(StepTrace::getNodeCode)
                .containsExactly("input", "parse");
        assertThat(result.getStepTrace()).extracting(StepTrace::getStatus)
                .containsExactly(StepTrace.SUCCESS, StepTrace.SUCCESS);
    }

    @Test
    @DisplayName("启用条件不满足：步骤跳过，流程仍成功")
    void skipsWhenConditionNotMatched() {
        WorkflowExecutor executor = executor(
                new FakeHandler("input", Set.of(), Set.of("files"), Map.of("files", List.of())));
        WorkflowStep step = step("input", 10);
        step.setEnabledWhen("hasKey('files')");

        WorkflowRunResult result = executor.executeSteps(List.of(step), Map.of(), "run-1");

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(result.getStepTrace()).hasSize(1);
        assertThat(result.getStepTrace().get(0).getStatus()).isEqualTo(StepTrace.SKIPPED);
        assertThat(result.getStepTrace().get(0).getError()).contains("启用条件");
    }

    @Test
    @DisplayName("依赖键缺失：步骤跳过并标注缺少的上下文键")
    void skipsWhenConsumesMissing() {
        WorkflowExecutor executor = executor(
                new FakeHandler("parse", Set.of("files"), Set.of("text"), Map.of("text", "正文")));

        WorkflowRunResult result = executor.executeSteps(List.of(step("parse", 10)), Map.of(), "run-1");

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(result.getStepTrace().get(0).getStatus()).isEqualTo(StepTrace.SKIPPED);
        assertThat(result.getStepTrace().get(0).getError()).contains("files");
    }

    @Test
    @DisplayName("FAIL_FAST：失败即终止，后续步骤标记未执行，运行失败")
    void failFastAbortsRemainingSteps() {
        WorkflowExecutor executor = executor(
                new FakeHandler("parse", Set.of(), Set.of("text"), null),
                new FakeHandler("output", Set.of(), Set.of("conclusion"), Map.of("conclusion", "PASS")));

        WorkflowRunResult result = executor.executeSteps(
                List.of(step("parse", 10), step("output", 20)), Map.of(), "run-1");

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.FAILED);
        assertThat(result.getError()).contains("解析服务不可用");
        assertThat(result.getStepTrace()).extracting(StepTrace::getStatus)
                .containsExactly(StepTrace.FAILED, StepTrace.SKIPPED);
        assertThat(result.getStepTrace().get(1).getError()).contains("流程已终止");
    }

    @Test
    @DisplayName("SKIP：失败记录后继续，运行标记为部分成功")
    void skipPolicyContinues() {
        WorkflowExecutor executor = executor(
                new FakeHandler("ragq", Set.of(), Set.of("context"), null),
                new FakeHandler("output", Set.of(), Set.of("conclusion"), Map.of("conclusion", "PASS")));
        WorkflowStep rag = step("ragq", 10);
        rag.setPolicy(WorkflowNodePolicies.SKIP);

        WorkflowRunResult result = executor.executeSteps(
                List.of(rag, step("output", 20)), Map.of(), "run-1");

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.PARTIAL);
        assertThat(result.getStepTrace()).extracting(StepTrace::getStatus)
                .containsExactly(StepTrace.SKIPPED, StepTrace.SUCCESS);
        assertThat(result.getOutput()).containsEntry("conclusion", "PASS");
    }

    @Test
    @DisplayName("RETRY：按配置重试，重试成功后记录尝试次数")
    void retrySucceedsOnSecondAttempt() {
        AtomicInteger attempts = new AtomicInteger();
        FakeHandler flaky = new FakeHandler("ai", Set.of(), Set.of("content"), Map.of("content", "ok")) {
            @Override
            public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input,
                                              Map<String, Object> context) {
                if (attempts.incrementAndGet() == 1) {
                    throw new IllegalStateException("模型通道超时");
                }
                return Map.of("content", "ok");
            }
        };
        WorkflowExecutor executor = executor(flaky);
        WorkflowStep step = step("ai", 10);
        step.setPolicy(WorkflowNodePolicies.RETRY);
        step.setConfig(Map.of("maxRetries", 1));

        WorkflowRunResult result = executor.executeSteps(List.of(step), Map.of(), "run-1");

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(result.getStepTrace().get(0).getAttempts()).isEqualTo(2);
        assertThat(attempts.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("结果聚合：引擎把前序步骤输出注入 branches")
    void injectsBranchesForAggregateStep() {
        List<Map<String, Object>> captured = new ArrayList<>();
        FakeHandler agg = new FakeHandler("agg", Set.of("branches"), Set.of("riskLevel"),
                Map.of("riskLevel", "LOW")) {
            @Override
            @SuppressWarnings("unchecked")
            public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input,
                                              Map<String, Object> context) {
                captured.addAll((List<Map<String, Object>>) input.get("branches"));
                return Map.of("riskLevel", "LOW");
            }
        };
        WorkflowExecutor executor = executor(
                new FakeHandler("rule", Set.of(), Set.of("rules"), Map.of("rules", List.of("r1"))), agg);

        WorkflowRunResult result = executor.executeSteps(
                List.of(step("rule", 10), step("agg", 20)), Map.of(), "run-1");

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(captured).hasSize(1);
        assertThat(captured.get(0)).containsEntry("from", "rule");
    }

    @Test
    @DisplayName("未注册节点：直接失败并终止")
    void unregisteredNodeFails() {
        WorkflowExecutor executor = executor();

        WorkflowRunResult result = executor.executeSteps(List.of(step("mystery", 10)), Map.of(), "run-1");

        assertThat(result.getStatus()).isEqualTo(WorkflowRunResult.FAILED);
        assertThat(result.getError()).contains("未注册处理器");
    }

    private WorkflowExecutor executor(WorkflowNodeHandler... handlers) {
        return new WorkflowExecutor(new RuleExpressionEngine(), List.of(handlers));
    }

    private WorkflowStep step(String code, int order) {
        WorkflowStep step = new WorkflowStep();
        step.setNodeCode(code);
        step.setNodeName(code);
        step.setOrder(order);
        step.setConfig(new LinkedHashMap<>());
        return step;
    }

    private static class FakeHandler implements WorkflowNodeHandler {

        private final String code;
        private final Set<String> consumes;
        private final Set<String> produces;
        private final Map<String, Object> output;

        FakeHandler(String code, Set<String> consumes, Set<String> produces, Map<String, Object> output) {
            this.code = code;
            this.consumes = consumes;
            this.produces = produces;
            this.output = output;
        }

        @Override
        public Set<String> types() {
            return Set.of(code);
        }

        @Override
        public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input,
                                          Map<String, Object> context) {
            if (output == null) {
                throw new IllegalStateException("解析服务不可用");
            }
            return new LinkedHashMap<>(output);
        }

        @Override
        public Set<String> consumes() {
            return consumes;
        }

        @Override
        public Set<String> produces() {
            return produces;
        }

        @Override
        public String defaultPolicy() {
            return WorkflowNodePolicies.FAIL_FAST;
        }
    }
}
