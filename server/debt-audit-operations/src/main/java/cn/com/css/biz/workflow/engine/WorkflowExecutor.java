package cn.com.css.biz.workflow.engine;

import cn.com.css.biz.rule.ExpressionException;
import cn.com.css.biz.rule.RuleExpressionEngine;
import cn.com.css.biz.workflow.dsl.WorkflowDefinition;
import cn.com.css.biz.workflow.dsl.WorkflowDslValidator;
import cn.com.css.biz.workflow.dsl.WorkflowEdge;
import cn.com.css.biz.workflow.dsl.WorkflowFailStrategy;
import cn.com.css.biz.workflow.dsl.WorkflowLookup;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.dsl.WorkflowStep;
import cn.com.css.common.exception.BizException;
import cn.com.css.common.tenant.TenantContext;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 编排 DSL v2 执行引擎：按有向无环图逐层调度节点，支持条件分支、并行分支与汇聚、
 * 子流程递归执行、节点级失败策略与节点追踪。
 *
 * <p>执行模型约束（生产加固）：
 * <ul>
 *   <li>并行节点提交到有界线程池，队列满时由调用线程直接执行，避免无界排队；</li>
 *   <li>子流程在父节点所在线程内串行执行，不再向同一线程池二次提交，消除嵌套等待死锁；</li>
 *   <li>每个节点等待结果时带超时，超时取消剩余任务并终止本次运行；</li>
 *   <li>线程池任务继承提交时的租户上下文，避免跨租户读写。</li>
 * </ul>
 */
@Component
public class WorkflowExecutor {

    public static final int MAX_SUBFLOW_DEPTH = 5;
    private static final int MAX_PARALLEL = 8;
    private static final int PARALLEL_QUEUE = MAX_PARALLEL * 16;
    private static final int DEFAULT_RETRIES = 2;
    private static final long DEFAULT_NODE_TIMEOUT_MS = 300_000L;

    private final RuleExpressionEngine expressionEngine;
    private final Map<String, WorkflowNodeHandler> handlers = new HashMap<>();
    private final ExecutorService pool;
    private final long nodeTimeoutMs;

    @Autowired
    public WorkflowExecutor(RuleExpressionEngine expressionEngine,
                            List<WorkflowNodeHandler> handlerBeans,
                            @Value("${app.workflow.node-timeout-ms:300000}") long nodeTimeoutMs) {
        this.expressionEngine = expressionEngine;
        this.nodeTimeoutMs = nodeTimeoutMs > 0 ? nodeTimeoutMs : DEFAULT_NODE_TIMEOUT_MS;
        for (WorkflowNodeHandler handler : handlerBeans) {
            for (String type : handler.types()) {
                handlers.put(type, handler);
            }
        }
        this.pool = new ThreadPoolExecutor(
                MAX_PARALLEL, MAX_PARALLEL, 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(PARALLEL_QUEUE),
                runnable -> {
                    Thread thread = new Thread(runnable, "workflow-executor");
                    thread.setDaemon(true);
                    return thread;
                },
                // 队列积压时退回调用线程执行，保证不丢任务也不无限排队
                new ThreadPoolExecutor.CallerRunsPolicy());
    }

    /** 测试与内部调用使用默认节点超时。 */
    WorkflowExecutor(RuleExpressionEngine expressionEngine, List<WorkflowNodeHandler> handlerBeans) {
        this(expressionEngine, handlerBeans, DEFAULT_NODE_TIMEOUT_MS);
    }

    @PreDestroy
    public void shutdown() {
        pool.shutdownNow();
    }

    public WorkflowRunResult execute(WorkflowDefinition definition, Map<String, Object> input) {
        return execute(definition, input, null, null);
    }

    public WorkflowRunResult execute(WorkflowDefinition definition, Map<String, Object> input,
                                     WorkflowLookup lookup) {
        return execute(definition, input, lookup, null);
    }

    /**
     * 执行流程定义。
     *
     * @param definition 流程定义
     * @param input      流程入参
     * @param lookup     子流程查询
     * @param workflowId 当前流程 ID，用于子流程循环引用检测
     */
    public WorkflowRunResult execute(WorkflowDefinition definition, Map<String, Object> input,
                                     WorkflowLookup lookup, Long workflowId) {
        if (definition == null || definition.getNodes() == null || definition.getNodes().isEmpty()) {
            throw new BizException("流程定义为空，无法执行");
        }
        Set<Long> chain = new LinkedHashSet<>();
        if (workflowId != null) {
            chain.add(workflowId);
        }
        return new Execution(definition, input == null ? Map.of() : input, lookup, 0, chain).run();
    }

    // ============================================================
    // 有序步骤执行
    // ============================================================

    /** 启用条件支持的表达式：hasKey('上下文键')，与节点编排口径一致。 */
    private static final Pattern STEP_HAS_KEY = Pattern.compile("hasKey\\('([^']+)'\\)");

    private static final Logger STEP_LOG = LoggerFactory.getLogger(WorkflowExecutor.class);

    /**
     * 有序步骤执行：按 order 依次执行步骤，逐步处理启用条件、依赖键、失败策略与轨迹记录。
     *
     * <ul>
     *   <li>节点自身 enabled=false 或 enabledWhen 不满足、必需上下文键缺失时步骤跳过；</li>
     *   <li>FAIL_FAST 失败即终止（运行 FAILED），SKIP 失败记录后继续，RETRY 按节点重试次数重试后降级跳过；</li>
     *   <li>结果聚合步骤按前序步骤的实际输出注入 branches，保持与图形编排一致的汇总口径；</li>
     *   <li>每步轨迹（状态、输入输出、错误、耗时）随结果返回，由服务层落库为节点执行轨迹。</li>
     * </ul>
     */
    public WorkflowRunResult executeSteps(List<WorkflowStep> steps, Map<String, Object> input, String traceId) {
        if (steps == null || steps.isEmpty()) {
            throw new BizException("流程未配置执行步骤，无法执行");
        }
        List<WorkflowStep> ordered = new ArrayList<>(steps);
        ordered.sort(Comparator.comparingInt(WorkflowStep::getOrder)
                .thenComparing(step -> step.getNodeCode() == null ? "" : step.getNodeCode()));
        Map<String, Object> context = new LinkedHashMap<>(input == null ? Map.of() : input);
        List<Map<String, Object>> branches = new ArrayList<>();
        List<StepTrace> traces = new ArrayList<>();
        long startedAt = System.currentTimeMillis();
        boolean aborted = false;
        boolean partial = false;
        String error = null;
        for (WorkflowStep step : ordered) {
            if (aborted) {
                traces.add(skipTrace(step, "流程已终止，步骤未执行"));
                continue;
            }
            StepOutcome outcome = runStep(step, context, branches);
            traces.add(outcome.trace());
            if (StepTrace.SUCCESS.equals(outcome.trace().getStatus())) {
                context.putAll(outcome.trace().getOutput());
                Map<String, Object> branch = new LinkedHashMap<>();
                branch.put("from", step.getNodeCode());
                branch.put("output", new LinkedHashMap<>(outcome.trace().getOutput()));
                branches.add(branch);
            }
            if (outcome.abort()) {
                aborted = true;
                if (error == null) {
                    error = outcome.trace().getError();
                }
            } else if (outcome.continuedFailure()) {
                partial = true;
                if (error == null) {
                    error = outcome.trace().getError();
                }
            }
        }
        WorkflowRunResult result = new WorkflowRunResult();
        result.setOutput(context);
        result.setStepTrace(traces);
        result.setDurationMs(System.currentTimeMillis() - startedAt);
        result.setError(error);
        result.setStatus(aborted ? WorkflowRunResult.FAILED
                : partial ? WorkflowRunResult.PARTIAL : WorkflowRunResult.SUCCESS);
        return result;
    }

    private record StepOutcome(StepTrace trace, boolean abort, boolean continuedFailure) {
    }

    private StepOutcome runStep(WorkflowStep step, Map<String, Object> context,
                                List<Map<String, Object>> branches) {
        long startedAt = System.currentTimeMillis();
        StepTrace trace = newTrace(step, startedAt);
        WorkflowNodeHandler handler = handlers.get(step.getNodeCode());
        if (handler == null) {
            trace.setStatus(StepTrace.FAILED);
            trace.setError("节点类型未注册处理器：" + step.getNodeCode());
            trace.setDurationMs(System.currentTimeMillis() - startedAt);
            trace.getLogs().add(log(NodeTraceLog.ERROR, trace.getError()));
            return new StepOutcome(trace, true, false);
        }
        WorkflowNode node = step.toNode();
        if (!handler.enabled(node, context)) {
            return skip(trace, startedAt, "节点自身判定不启用");
        }
        if (!conditionMatches(step.getEnabledWhen(), context)) {
            return skip(trace, startedAt, "不满足启用条件：" + step.getEnabledWhen());
        }
        Map<String, Object> stepInput = new LinkedHashMap<>(context);
        if (WorkflowNodeTypes.AGG.equals(step.getNodeCode())) {
            // 聚合步骤的分支数据由引擎按前序步骤输出注入，依赖校验也以注入后的入参为准
            stepInput.put("branches", new ArrayList<>(branches));
        }
        for (String key : handler.consumes()) {
            if (stepInput.get(key) == null) {
                return skip(trace, startedAt, "缺少必需的上下文数据：" + key);
            }
        }
        String policy = resolveStepPolicy(step, handler);
        int attempts = WorkflowNodePolicies.RETRY.equals(policy) ? maxAttempts(node) : 1;
        trace.setAttempts(attempts);
        trace.setInput(new LinkedHashMap<>(stepInput));
        trace.getLogs().add(log(NodeTraceLog.INFO,
                "开始执行，输入字段 " + stepInput.size() + " 个，失败策略 " + policy));
        String error = null;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            if (attempt > 1) {
                trace.getLogs().add(log(NodeTraceLog.WARN, "第 " + attempt + " 次执行开始（重试）"));
            }
            try {
                Map<String, Object> execContext = new LinkedHashMap<>();
                execContext.put("nodeId", step.getNodeCode());
                execContext.put("depth", 0);
                Map<String, Object> output = handler.handle(node, stepInput, execContext);
                Map<String, Object> safe = output == null
                        ? new LinkedHashMap<>() : new LinkedHashMap<>(output);
                trace.setStatus(StepTrace.SUCCESS);
                trace.setOutput(safe);
                trace.setDurationMs(System.currentTimeMillis() - startedAt);
                trace.getLogs().add(log(NodeTraceLog.INFO, "执行成功，输出字段 " + safe.size() + " 个"));
                return new StepOutcome(trace, false, false);
            } catch (RuntimeException e) {
                error = message(e);
                trace.getLogs().add(log(NodeTraceLog.ERROR, "第 " + attempt + " 次执行失败：" + error));
            }
        }
        trace.setDurationMs(System.currentTimeMillis() - startedAt);
        if (WorkflowNodePolicies.FAIL_FAST.equals(policy)) {
            trace.setStatus(StepTrace.FAILED);
            trace.setError(error);
            trace.getLogs().add(log(NodeTraceLog.ERROR, "步骤失败，按终止策略停止流程"));
            return new StepOutcome(trace, true, false);
        }
        trace.setStatus(StepTrace.SKIPPED);
        trace.setError("执行失败，按 " + policy + " 策略跳过：" + error);
        trace.getLogs().add(log(NodeTraceLog.WARN, trace.getError()));
        return new StepOutcome(trace, false, true);
    }

    private StepTrace newTrace(WorkflowStep step, long startedAt) {
        StepTrace trace = new StepTrace();
        trace.setStepId(step.getId());
        trace.setNodeCode(step.getNodeCode());
        trace.setNodeName(step.getNodeName());
        trace.setOrder(step.getOrder());
        trace.setStartEpochMs(startedAt);
        trace.setStatus(StepTrace.SKIPPED);
        return trace;
    }

    private StepOutcome skip(StepTrace trace, long startedAt, String reason) {
        trace.setStatus(StepTrace.SKIPPED);
        trace.setError(reason);
        trace.setDurationMs(System.currentTimeMillis() - startedAt);
        trace.getLogs().add(log(NodeTraceLog.WARN, "步骤跳过：" + reason));
        return new StepOutcome(trace, false, false);
    }

    private StepTrace skipTrace(WorkflowStep step, String reason) {
        long now = System.currentTimeMillis();
        StepTrace trace = newTrace(step, now);
        trace.setStatus(StepTrace.SKIPPED);
        trace.setError(reason);
        trace.setDurationMs(0L);
        trace.getLogs().add(log(NodeTraceLog.WARN, "步骤跳过：" + reason));
        return trace;
    }

    private String resolveStepPolicy(WorkflowStep step, WorkflowNodeHandler handler) {
        String configured = WorkflowNodePolicies.parse(step.getPolicy());
        if (configured != null) {
            return configured;
        }
        String fallback = WorkflowNodePolicies.parse(handler.defaultPolicy());
        return fallback == null ? WorkflowNodePolicies.FAIL_FAST : fallback;
    }

    private int maxAttempts(WorkflowNode node) {
        Object value = node.getConfig() == null ? null : node.getConfig().get("maxRetries");
        int retries = DEFAULT_RETRIES;
        if (value instanceof Number number) {
            retries = Math.max(0, Math.min(number.intValue(), WorkflowDslValidator.MAX_RETRIES));
        }
        return retries + 1;
    }

    /** 启用条件解析：仅支持 hasKey('key')，无法解析的表达式按不启用处理并告警。 */
    private boolean conditionMatches(String expression, Map<String, Object> context) {
        if (expression == null || expression.isBlank()) {
            return true;
        }
        Matcher matcher = STEP_HAS_KEY.matcher(expression.trim());
        if (!matcher.matches()) {
            STEP_LOG.warn("无法解析的步骤启用条件表达式：{}，按不执行处理", expression);
            return false;
        }
        return context.get(matcher.group(1)) != null;
    }

    /**
     * 断点调试运行：执行到断点节点前暂停，返回已执行节点追踪与可恢复的调试状态。
     */
    public WorkflowRunResult debugExecute(WorkflowDefinition definition, Map<String, Object> input,
                                          WorkflowLookup lookup, Long workflowId,
                                          Set<String> breakpoints) {
        if (definition == null || definition.getNodes() == null || definition.getNodes().isEmpty()) {
            throw new BizException("流程定义为空，无法执行");
        }
        Set<Long> chain = new LinkedHashSet<>();
        if (workflowId != null) {
            chain.add(workflowId);
        }
        return new Execution(definition, input == null ? Map.of() : input, lookup, 0, chain,
                breakpoints == null ? Set.of() : breakpoints).run();
    }

    /**
     * 从暂停状态继续执行；调用方需先移除当前断点，避免在同一节点重复暂停。
     */
    public WorkflowRunResult debugResume(WorkflowDefinition definition, Map<String, Object> input,
                                         WorkflowLookup lookup, Long workflowId,
                                         WorkflowDebugState state, Set<String> breakpoints) {
        if (state == null) {
            throw new BizException("调试状态为空，无法继续执行");
        }
        Set<Long> chain = new LinkedHashSet<>();
        if (workflowId != null) {
            chain.add(workflowId);
        }
        Execution execution = new Execution(definition, input == null ? Map.of() : input, lookup, 0, chain,
                breakpoints == null ? Set.of() : breakpoints);
        execution.restore(state);
        return execution.run();
    }

    /**
     * 单节点调试：使用模拟入参执行指定节点，不推进流程，用于验证节点配置。
     */
    public NodeDebugResult debugNode(WorkflowDefinition definition, String nodeId,
                                     Map<String, Object> input, WorkflowLookup lookup,
                                     Long workflowId) {
        if (definition == null || definition.getNodes() == null || definition.getNodes().isEmpty()) {
            throw new BizException("流程定义为空，无法调试");
        }
        Set<Long> chain = new LinkedHashSet<>();
        if (workflowId != null) {
            chain.add(workflowId);
        }
        Execution execution = new Execution(definition, input == null ? Map.of() : input, lookup, 0, chain);
        return execution.debugNode(nodeId, input == null ? Map.of() : input);
    }

    // ============================================================
    // 执行上下文
    // ============================================================
    private enum EdgeState { PENDING, ACTIVE, SKIPPED }

    private enum NodeState { PENDING, RUNNING, SUCCESS, FAILED, SKIPPED }

    private record NodeExecution(Map<String, Object> output, Map<String, EdgeState> decisions) {
    }

    private static final class NodeOutcome {
        private String nodeId;
        private NodeState state;
        private boolean continueFlow;
        private boolean abort;
        private Map<String, Object> output;
        private Map<String, EdgeState> decisions;
        private NodeTrace trace;

        static NodeOutcome of(WorkflowNode node, NodeState state, boolean continueFlow, boolean abort,
                              Map<String, Object> output, Map<String, EdgeState> decisions, NodeTrace trace) {
            NodeOutcome outcome = new NodeOutcome();
            outcome.nodeId = node.getId();
            outcome.state = state;
            outcome.continueFlow = continueFlow;
            outcome.abort = abort;
            outcome.output = output;
            outcome.decisions = decisions;
            outcome.trace = trace;
            return outcome;
        }
    }

    private final class Execution {

        private final WorkflowDefinition definition;
        private final Map<String, Object> workflowInput;
        private final WorkflowLookup lookup;
        private final int depth;
        private final Set<Long> chain;
        private final Map<String, WorkflowNode> nodes = new LinkedHashMap<>();
        private final Map<String, List<WorkflowEdge>> outgoing = new LinkedHashMap<>();
        private final Map<String, List<WorkflowEdge>> incoming = new LinkedHashMap<>();
        private final Map<String, EdgeState> edgeStates = new HashMap<>();
        private final Map<String, NodeState> nodeStates = new HashMap<>();
        private final Map<String, Map<String, Object>> outputs = new HashMap<>();
        private final List<NodeTrace> traces = new ArrayList<>();
        private final Set<String> tracedNodes = new HashSet<>();
        private final WorkflowFailStrategy defaultStrategy;
        private final Set<String> breakpoints;
        /** 是否允许把本轮就绪节点提交线程池；子流程内联执行为 false，避免嵌套占用线程池 */
        private final boolean parallel;
        private String endNodeId;
        private boolean aborted;
        private boolean partial;
        private boolean paused;
        private String pendingNodeId;
        private long accumulatedMs;

        Execution(WorkflowDefinition definition, Map<String, Object> workflowInput, WorkflowLookup lookup,
                  int depth, Set<Long> chain) {
            this(definition, workflowInput, lookup, depth, chain, Set.of(), true);
        }

        Execution(WorkflowDefinition definition, Map<String, Object> workflowInput, WorkflowLookup lookup,
                  int depth, Set<Long> chain, Set<String> breakpoints) {
            this(definition, workflowInput, lookup, depth, chain, breakpoints, true);
        }

        Execution(WorkflowDefinition definition, Map<String, Object> workflowInput, WorkflowLookup lookup,
                  int depth, Set<Long> chain, Set<String> breakpoints, boolean parallel) {
            this.definition = definition;
            this.workflowInput = workflowInput;
            this.lookup = lookup;
            this.depth = depth;
            this.chain = chain;
            this.breakpoints = breakpoints == null ? Set.of() : breakpoints;
            this.parallel = parallel;
            WorkflowFailStrategy parsed = WorkflowFailStrategy.parse(definition.getFailStrategy(),
                    WorkflowFailStrategy.ABORT);
            this.defaultStrategy = parsed == null ? WorkflowFailStrategy.ABORT : parsed;
            for (WorkflowNode node : definition.getNodes()) {
                if (node == null || node.getId() == null) {
                    continue;
                }
                nodes.put(node.getId(), node);
                outgoing.put(node.getId(), new ArrayList<>());
                incoming.put(node.getId(), new ArrayList<>());
                nodeStates.put(node.getId(), NodeState.PENDING);
            }
            for (WorkflowEdge edge : definition.getEdges() == null ? List.<WorkflowEdge>of() : definition.getEdges()) {
                if (edge == null || !nodes.containsKey(edge.getFrom()) || !nodes.containsKey(edge.getTo())) {
                    continue;
                }
                outgoing.get(edge.getFrom()).add(edge);
                incoming.get(edge.getTo()).add(edge);
                edgeStates.put(key(edge), EdgeState.PENDING);
            }
            for (WorkflowNode node : nodes.values()) {
                if (incoming.get(node.getId()).isEmpty()) {
                    continue;
                }
                if (outgoing.get(node.getId()).isEmpty()) {
                    endNodeId = node.getId();
                }
            }
            if (endNodeId == null) {
                nodes.values().stream()
                        .filter(node -> outgoing.get(node.getId()).isEmpty())
                        .findFirst()
                        .ifPresent(node -> endNodeId = node.getId());
            }
        }

        WorkflowRunResult run() {
            long startedAt = System.currentTimeMillis();
            int guard = 0;
            int maxWaves = definition.getNodes().size() * 3 + 10;
            while (!aborted && guard++ < maxWaves) {
                List<WorkflowNode> ready = collectReady();
                if (ready.isEmpty()) {
                    break;
                }
                WorkflowNode breakpoint = ready.stream()
                        .filter(node -> breakpoints.contains(node.getId()))
                        .findFirst().orElse(null);
                if (breakpoint != null) {
                    paused = true;
                    pendingNodeId = breakpoint.getId();
                    break;
                }
                List<NodeOutcome> outcomes = parallel && !ready.isEmpty()
                        ? runParallel(ready) : runInline(ready);
                for (NodeOutcome outcome : outcomes) {
                    apply(outcome);
                }
            }
            long elapsed = accumulatedMs + (System.currentTimeMillis() - startedAt);
            if (paused) {
                WorkflowRunResult pausedResult = new WorkflowRunResult();
                pausedResult.setStatus(WorkflowRunResult.PAUSED);
                pausedResult.setPaused(true);
                pausedResult.setPendingNodeId(pendingNodeId);
                pausedResult.setTrace(new ArrayList<>(traces));
                pausedResult.setDurationMs(elapsed);
                pausedResult.setState(snapshotState(elapsed));
                return pausedResult;
            }
            finishRemaining();

            WorkflowRunResult result = new WorkflowRunResult();
            result.setTrace(traces);
            result.setDurationMs(elapsed);
            result.setOutput(endNodeId == null ? new LinkedHashMap<>()
                    : new LinkedHashMap<>(outputs.getOrDefault(endNodeId, Map.of())));
            result.setError(traces.stream()
                    .filter(trace -> NodeTrace.FAILED.equals(trace.getStatus()))
                    .map(NodeTrace::getError)
                    .filter(Objects::nonNull)
                    .findFirst().orElse(null));
            if (aborted) {
                result.setStatus(WorkflowRunResult.FAILED);
            } else if (endNodeId != null && nodeStates.get(endNodeId) != NodeState.SUCCESS) {
                result.setStatus(WorkflowRunResult.FAILED);
            } else if (partial) {
                result.setStatus(WorkflowRunResult.PARTIAL);
            } else {
                result.setStatus(WorkflowRunResult.SUCCESS);
            }
            return result;
        }

        /**
         * 并行执行本轮就绪节点：提交线程池并按节点超时等待，任一超时即取消剩余节点。
         */
        private List<NodeOutcome> runParallel(List<WorkflowNode> ready) {
            List<Future<NodeOutcome>> futures = new ArrayList<>(ready.size());
            for (WorkflowNode node : ready) {
                nodeStates.put(node.getId(), NodeState.RUNNING);
                futures.add(submit(node));
            }
            List<NodeOutcome> outcomes = new ArrayList<>(ready.size());
            try {
                for (Future<NodeOutcome> future : futures) {
                    outcomes.add(future.get(nodeTimeoutMs, TimeUnit.MILLISECONDS));
                }
                return outcomes;
            } catch (InterruptedException e) {
                cancelAll(futures);
                Thread.currentThread().interrupt();
                throw new BizException("流程执行被中断");
            } catch (TimeoutException e) {
                cancelAll(futures);
                throw new BizException("节点执行超时（超过 " + nodeTimeoutMs + " ms），已取消剩余节点");
            } catch (ExecutionException e) {
                cancelAll(futures);
                Throwable cause = e.getCause() == null ? e : e.getCause();
                throw new BizException("流程执行异常：" + message(cause));
            }
        }

        /** 串行执行本轮就绪节点（子流程内联路径），不再向线程池提交，避免嵌套等待。 */
        private List<NodeOutcome> runInline(List<WorkflowNode> ready) {
            List<NodeOutcome> outcomes = new ArrayList<>(ready.size());
            for (WorkflowNode node : ready) {
                nodeStates.put(node.getId(), NodeState.RUNNING);
                outcomes.add(executeNode(node));
            }
            return outcomes;
        }

        private Future<NodeOutcome> submit(WorkflowNode node) {
            Long tenantId = TenantContext.get();
            boolean platform = TenantContext.isPlatform();
            // 登录态与租户一并在提交时快照，池线程内恢复，保证节点访问项目级知识库等受数据权限约束的资源
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            return pool.submit(() -> withTenant(tenantId, platform,
                    () -> withAuthentication(authentication, () -> executeNode(node))));
        }

        private void cancelAll(List<Future<NodeOutcome>> futures) {
            futures.forEach(future -> future.cancel(true));
        }

        private WorkflowDebugState snapshotState(long elapsed) {
            WorkflowDebugState state = new WorkflowDebugState();
            nodeStates.forEach((key, value) -> state.getNodeStates().put(key, value.name()));
            edgeStates.forEach((key, value) -> state.getEdgeStates().put(key, value.name()));
            outputs.forEach((key, value) -> state.getOutputs().put(key, new LinkedHashMap<>(value)));
            state.setTraces(new ArrayList<>(traces));
            state.setTracedNodes(new ArrayList<>(tracedNodes));
            state.setWorkflowInput(new LinkedHashMap<>(workflowInput));
            state.setAborted(aborted);
            state.setPartial(partial);
            state.setEndNodeId(endNodeId);
            state.setElapsedMs(elapsed);
            return state;
        }

        private void restore(WorkflowDebugState state) {
            if (state.getNodeStates() != null) {
                state.getNodeStates().forEach((key, value) -> {
                    if (nodeStates.containsKey(key) && value != null) {
                        nodeStates.put(key, NodeState.valueOf(value));
                    }
                });
            }
            if (state.getEdgeStates() != null) {
                state.getEdgeStates().forEach((key, value) -> {
                    if (edgeStates.containsKey(key) && value != null) {
                        edgeStates.put(key, EdgeState.valueOf(value));
                    }
                });
            }
            if (state.getOutputs() != null) {
                state.getOutputs().forEach((key, value) ->
                        outputs.put(key, value == null ? new LinkedHashMap<>() : new LinkedHashMap<>(value)));
            }
            traces.clear();
            if (state.getTraces() != null) {
                traces.addAll(state.getTraces());
            }
            tracedNodes.clear();
            if (state.getTracedNodes() != null) {
                tracedNodes.addAll(state.getTracedNodes());
            }
            aborted = state.isAborted();
            partial = state.isPartial();
            endNodeId = state.getEndNodeId();
            accumulatedMs = state.getElapsedMs();
        }

        NodeDebugResult debugNode(String nodeId, Map<String, Object> input) {
            WorkflowNode node = nodes.get(nodeId);
            if (node == null) {
                throw new BizException("节点不存在：" + nodeId);
            }
            Map<String, Object> mockInput = new LinkedHashMap<>(input == null ? Map.of() : input);
            NodeOutcome outcome = executeNodeWithInput(node, mockInput);
            NodeDebugResult result = new NodeDebugResult();
            result.setTrace(outcome.trace);
            result.setOutput(outcome.output == null
                    ? new LinkedHashMap<>() : new LinkedHashMap<>(outcome.output));
            if (outcome.decisions != null) {
                outcome.decisions.entrySet().stream()
                        .filter(entry -> entry.getValue() == EdgeState.ACTIVE)
                        .map(Map.Entry::getKey)
                        .forEach(result.getRoutedEdges()::add);
            }
            return result;
        }

        private List<WorkflowNode> collectReady() {
            List<WorkflowNode> ready = new ArrayList<>();
            for (WorkflowNode node : definition.getNodes()) {
                if (node == null || nodeStates.get(node.getId()) != NodeState.PENDING) {
                    continue;
                }
                List<WorkflowEdge> ins = incoming.getOrDefault(node.getId(), List.of());
                if (ins.isEmpty()) {
                    ready.add(node);
                    continue;
                }
                boolean pending = ins.stream()
                        .anyMatch(edge -> edgeStates.get(key(edge)) == EdgeState.PENDING);
                if (pending) {
                    continue;
                }
                boolean active = ins.stream()
                        .anyMatch(edge -> edgeStates.get(key(edge)) == EdgeState.ACTIVE);
                if (!active) {
                    skipNode(node, "上游分支均未执行，节点跳过");
                    continue;
                }
                ready.add(node);
            }
            return ready;
        }

        private NodeOutcome executeNode(WorkflowNode node) {
            return executeNodeWithInput(node, buildInput(node));
        }

        private NodeOutcome executeNodeWithInput(WorkflowNode node, Map<String, Object> input) {
            long startedAt = System.currentTimeMillis();
            WorkflowFailStrategy strategy = resolveStrategy(node);
            int maxAttempts = strategy == WorkflowFailStrategy.RETRY
                    ? Math.max(1, retries(node) + 1) : 1;
            List<NodeTraceLog> logs = new ArrayList<>();
            logs.add(log(NodeTraceLog.INFO, "开始执行，输入字段 " + input.size()
                    + " 个，失败策略 " + strategy.name()));
            if (maxAttempts > 1) {
                logs.add(log(NodeTraceLog.INFO, "最多执行 " + maxAttempts + " 次（含 "
                        + (maxAttempts - 1) + " 次重试）"));
            }
            String error = null;
            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                if (attempt > 1) {
                    logs.add(log(NodeTraceLog.WARN, "第 " + attempt + " 次执行开始（重试）"));
                }
                try {
                    NodeExecution execution = executeOnce(node, input);
                    long duration = System.currentTimeMillis() - startedAt;
                    appendExecutionLogs(node, execution, logs);
                    logs.add(log(NodeTraceLog.INFO, "执行成功，耗时 " + duration + " ms"));
                    return NodeOutcome.of(node, NodeState.SUCCESS, false, false,
                            execution.output(), execution.decisions(),
                            trace(node, NodeTrace.SUCCESS, input, execution.output(), null, attempt,
                                    startedAt, duration, logs));
                } catch (RuntimeException e) {
                    error = message(e);
                    logs.add(log(NodeTraceLog.ERROR, "第 " + attempt + " 次执行失败：" + error));
                }
            }
            long duration = System.currentTimeMillis() - startedAt;
            if (strategy == WorkflowFailStrategy.SKIP) {
                logs.add(log(NodeTraceLog.WARN, "失败策略为跳过，节点标记为已跳过并继续后续节点"));
                NodeTrace skipped = trace(node, NodeTrace.SKIPPED, input, Map.of(), error, maxAttempts,
                        startedAt, duration, logs);
                return NodeOutcome.of(node, NodeState.SKIPPED, false, false, Map.of(), null, skipped);
            }
            logs.add(log(NodeTraceLog.ERROR, strategy == WorkflowFailStrategy.CONTINUE
                    ? "节点失败，按继续策略执行后续节点"
                    : "节点失败，按终止策略停止流程"));
            NodeTrace failed = trace(node, NodeTrace.FAILED, input, Map.of(), error, maxAttempts,
                    startedAt, duration, logs);
            boolean continueFlow = strategy == WorkflowFailStrategy.CONTINUE;
            return NodeOutcome.of(node, NodeState.FAILED, continueFlow, !continueFlow,
                    Map.of(), null, failed);
        }

        private void appendExecutionLogs(WorkflowNode node, NodeExecution execution,
                                         List<NodeTraceLog> logs) {
            if (execution.decisions() != null) {
                execution.decisions().forEach((edge, state) ->
                        logs.add(log(NodeTraceLog.INFO, "分支 " + edge + " → " + state.name())));
                return;
            }
            if (WorkflowNodeTypes.FORK.equals(node.getType())) {
                logs.add(log(NodeTraceLog.INFO, "并行分发 "
                        + outgoing.getOrDefault(node.getId(), List.of()).size() + " 条出线"));
            } else if (WorkflowNodeTypes.SUBFLOW.equals(node.getType())) {
                Object workflowId = node.getConfig() == null ? null : node.getConfig().get("workflowId");
                logs.add(log(NodeTraceLog.INFO, "调用子流程：" + workflowId));
            } else {
                logs.add(log(NodeTraceLog.INFO, "输出字段 " + execution.output().size() + " 个"));
            }
        }

        private NodeExecution executeOnce(WorkflowNode node, Map<String, Object> input) {
            String type = node.getType();
            if (WorkflowNodeTypes.COND.equals(type)) {
                Map<String, EdgeState> decisions = routeCond(node, input);
                Map<String, Object> output = new LinkedHashMap<>(input);
                output.put("_routed", decisions.entrySet().stream()
                        .filter(entry -> entry.getValue() == EdgeState.ACTIVE)
                        .map(Map.Entry::getKey).toList());
                return new NodeExecution(output, decisions);
            }
            if (WorkflowNodeTypes.FORK.equals(type)) {
                return new NodeExecution(new LinkedHashMap<>(input), null);
            }
            if (WorkflowNodeTypes.SUBFLOW.equals(type)) {
                return new NodeExecution(executeSubflow(node, input), null);
            }
            WorkflowNodeHandler handler = handlers.get(type);
            if (handler == null) {
                throw new BizException("节点类型未注册处理器：" + type);
            }
            Map<String, Object> context = new LinkedHashMap<>();
            context.put("workflowName", definition.getName());
            context.put("nodeId", node.getId());
            context.put("depth", depth);
            Map<String, Object> output = handler.handle(node, input, context);
            // 统一回填节点标识：下游按 nodeType 区分分支来源（如聚合节点区分规则结论与指标结果）
            Map<String, Object> enriched = output == null ? new LinkedHashMap<>() : new LinkedHashMap<>(output);
            enriched.put("nodeId", node.getId());
            enriched.put("nodeType", node.getType());
            enriched.put("nodeName", node.getName());
            return new NodeExecution(enriched, null);
        }

        private Map<String, EdgeState> routeCond(WorkflowNode node, Map<String, Object> input) {
            List<WorkflowEdge> outs = outgoing.getOrDefault(node.getId(), List.of());
            Map<String, EdgeState> decisions = new LinkedHashMap<>();
            for (WorkflowEdge edge : outs) {
                decisions.put(key(edge), EdgeState.SKIPPED);
            }
            List<WorkflowEdge> conditionEdges = new ArrayList<>();
            WorkflowEdge defaultEdge = null;
            for (WorkflowEdge edge : outs) {
                if (edge.getCondition() == null || edge.getCondition().isBlank()) {
                    if (defaultEdge == null) {
                        defaultEdge = edge;
                    }
                } else {
                    conditionEdges.add(edge);
                }
            }
            Map<String, Object> variables = new LinkedHashMap<>(workflowInput);
            variables.putAll(input);
            if ("multi".equals(WorkflowDslValidator.condMode(node))) {
                boolean matched = false;
                for (WorkflowEdge edge : conditionEdges) {
                    if (matches(edge.getCondition(), variables)) {
                        decisions.put(key(edge), EdgeState.ACTIVE);
                        matched = true;
                    }
                }
                if (!matched) {
                    if (defaultEdge == null) {
                        throw new BizException("条件节点「" + node.getName() + "」没有命中的分支");
                    }
                    decisions.put(key(defaultEdge), EdgeState.ACTIVE);
                }
                return decisions;
            }
            WorkflowEdge chosen = null;
            for (WorkflowEdge edge : conditionEdges) {
                if (matches(edge.getCondition(), variables)) {
                    chosen = edge;
                    break;
                }
            }
            if (chosen == null) {
                chosen = defaultEdge;
            }
            if (chosen == null) {
                throw new BizException("条件节点「" + node.getName() + "」没有命中的分支");
            }
            decisions.put(key(chosen), EdgeState.ACTIVE);
            return decisions;
        }

        private boolean matches(String expression, Map<String, Object> variables) {
            try {
                return expressionEngine.evaluate(expression, variables).isPassed();
            } catch (ExpressionException e) {
                throw new BizException("条件表达式求值失败：" + expression + "，" + e.getMessage());
            }
        }

        private Map<String, Object> executeSubflow(WorkflowNode node, Map<String, Object> input) {
            Long workflowId = WorkflowDslValidator.readWorkflowId(node);
            if (workflowId == null) {
                throw new BizException("子流程节点「" + node.getName() + "」缺少 workflowId 配置");
            }
            if (depth + 1 > MAX_SUBFLOW_DEPTH) {
                throw new BizException("子流程嵌套深度超过 " + MAX_SUBFLOW_DEPTH + " 层");
            }
            if (chain.contains(workflowId)) {
                throw new BizException("子流程存在循环引用：" + workflowId);
            }
            if (lookup == null) {
                throw new BizException("未配置子流程查询，无法执行子流程：" + workflowId);
            }
            WorkflowDefinition child = lookup.find(workflowId);
            if (child == null) {
                throw new BizException("子流程不存在：" + workflowId);
            }
            Set<Long> nextChain = new LinkedHashSet<>(chain);
            nextChain.add(workflowId);
            // 子流程在父节点所在线程内串行执行：不再占用线程池线程，从根上消除嵌套死锁
            WorkflowRunResult childResult = new Execution(child, input, lookup, depth + 1, nextChain,
                    Set.of(), false).run();
            if (WorkflowRunResult.FAILED.equals(childResult.getStatus())) {
                throw new BizException("子流程执行失败：" + workflowId
                        + (childResult.getError() == null ? "" : "，" + childResult.getError()));
            }
            Map<String, Object> output = childResult.getOutput() == null
                    ? new LinkedHashMap<>() : new LinkedHashMap<>(childResult.getOutput());
            output.put("subFlowStatus", childResult.getStatus());
            output.put("subFlowTraceCount", childResult.getTrace().size());
            return output;
        }

        private Map<String, Object> buildInput(WorkflowNode node) {
            List<WorkflowEdge> ins = incoming.getOrDefault(node.getId(), List.of());
            Map<String, Object> input = new LinkedHashMap<>();
            if (ins.isEmpty()) {
                input.putAll(workflowInput);
                return input;
            }
            List<Map<String, Object>> branches = new ArrayList<>();
            for (WorkflowEdge edge : ins) {
                if (edgeStates.get(key(edge)) != EdgeState.ACTIVE) {
                    continue;
                }
                Map<String, Object> upstream = outputs.get(edge.getFrom());
                if (upstream == null) {
                    upstream = Map.of();
                }
                input.putAll(upstream);
                Map<String, Object> branch = new LinkedHashMap<>();
                branch.put("from", edge.getFrom());
                branch.put("output", upstream);
                branches.add(branch);
            }
            if (WorkflowNodeTypes.AGG.equals(node.getType())) {
                input.put("branches", branches);
            }
            return input;
        }

        private void apply(NodeOutcome outcome) {
            nodeStates.put(outcome.nodeId, outcome.state);
            if (outcome.output != null && !outcome.output.isEmpty()) {
                outputs.put(outcome.nodeId, outcome.output);
            }
            if (outcome.trace != null && tracedNodes.add(outcome.nodeId)) {
                traces.add(outcome.trace);
            }
            if (outcome.abort) {
                aborted = true;
            }
            if (outcome.state == NodeState.FAILED && outcome.continueFlow) {
                partial = true;
            }
            for (WorkflowEdge edge : outgoing.getOrDefault(outcome.nodeId, List.of())) {
                if (outcome.state == NodeState.SUCCESS) {
                    EdgeState decision = outcome.decisions == null ? null : outcome.decisions.get(key(edge));
                    edgeStates.put(key(edge), decision == null ? EdgeState.ACTIVE : decision);
                } else if (outcome.state == NodeState.FAILED && outcome.continueFlow) {
                    edgeStates.put(key(edge), EdgeState.ACTIVE);
                } else {
                    edgeStates.put(key(edge), EdgeState.SKIPPED);
                }
            }
        }

        private void skipNode(WorkflowNode node, String reason) {
            nodeStates.put(node.getId(), NodeState.SKIPPED);
            if (tracedNodes.add(node.getId())) {
                traces.add(trace(node, NodeTrace.SKIPPED, Map.of(), Map.of(), reason, 0,
                        System.currentTimeMillis(), 0,
                        List.of(log(NodeTraceLog.WARN, "节点跳过：" + reason))));
            }
            for (WorkflowEdge edge : outgoing.getOrDefault(node.getId(), List.of())) {
                edgeStates.put(key(edge), EdgeState.SKIPPED);
            }
        }

        private void finishRemaining() {
            for (WorkflowNode node : nodes.values()) {
                NodeState state = nodeStates.get(node.getId());
                if (state == NodeState.SUCCESS || state == NodeState.FAILED || state == NodeState.SKIPPED) {
                    continue;
                }
                if (tracedNodes.add(node.getId())) {
                    String reason = aborted ? "流程终止，节点未执行" : "前置分支未满足，节点未执行";
                    traces.add(trace(node, NodeTrace.SKIPPED, Map.of(), Map.of(), reason, 0,
                            System.currentTimeMillis(), 0,
                            List.of(log(NodeTraceLog.WARN, "节点跳过：" + reason))));
                }
                nodeStates.put(node.getId(), NodeState.SKIPPED);
            }
        }

        private WorkflowFailStrategy resolveStrategy(WorkflowNode node) {
            WorkflowFailStrategy own = WorkflowFailStrategy.parse(node.getFailStrategy(), null);
            return own == null ? defaultStrategy : own;
        }

        private int retries(WorkflowNode node) {
            Object value = node.getConfig() == null ? null : node.getConfig().get("maxRetries");
            if (value instanceof Number number) {
                return Math.max(0, Math.min(number.intValue(), WorkflowDslValidator.MAX_RETRIES));
            }
            return DEFAULT_RETRIES;
        }

        private NodeTrace trace(WorkflowNode node, String status, Map<String, Object> input,
                                Map<String, Object> output, String error, int attempts,
                                long startedAt, long duration) {
            return trace(node, status, input, output, error, attempts, startedAt, duration, List.of());
        }

        private NodeTrace trace(WorkflowNode node, String status, Map<String, Object> input,
                                Map<String, Object> output, String error, int attempts,
                                long startedAt, long duration, List<NodeTraceLog> logs) {
            NodeTrace trace = new NodeTrace();
            trace.setNodeId(node.getId());
            trace.setNodeType(node.getType());
            trace.setNodeName(node.getName());
            trace.setStatus(status);
            trace.setError(error);
            trace.setAttempts(attempts);
            trace.setStartEpochMs(startedAt);
            trace.setDurationMs(duration);
            trace.setInput(input == null ? new LinkedHashMap<>() : new LinkedHashMap<>(input));
            trace.setOutput(output == null ? new LinkedHashMap<>() : new LinkedHashMap<>(output));
            trace.setLogs(logs == null ? new ArrayList<>() : new ArrayList<>(logs));
            return trace;
        }
    }

    private static NodeTraceLog log(String level, String message) {
        return new NodeTraceLog(level, message);
    }

    /** 线程池任务继承提交时的租户上下文，节点内的数据库读写不会串租户。 */
    private static <T> T withTenant(Long tenantId, boolean platform, Supplier<T> action) {
        if (platform) {
            return TenantContext.platform(action);
        }
        long effective = tenantId == null ? TenantContext.DEFAULT_TENANT_ID : tenantId;
        return TenantContext.runAs(effective, action);
    }

    /** 池线程内恢复提交线程的登录态，执行完成后还原，避免复用线程串用户。 */
    private static <T> T withAuthentication(Authentication authentication, Supplier<T> action) {
        if (authentication == null) {
            return action.get();
        }
        SecurityContext previous = SecurityContextHolder.getContext();
        SecurityContext current = SecurityContextHolder.createEmptyContext();
        current.setAuthentication(authentication);
        SecurityContextHolder.setContext(current);
        try {
            return action.get();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    private static String key(WorkflowEdge edge) {
        return edge.getFrom() + "->" + edge.getTo();
    }

    private static String message(Throwable throwable) {
        if (throwable == null) {
            return "未知错误";
        }
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? throwable.getClass().getSimpleName() : message;
    }
}
