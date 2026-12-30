package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.WorkflowDebugNodeRequest;
import cn.com.css.biz.dto.WorkflowDebugResumeRequest;
import cn.com.css.biz.dto.WorkflowDebugRunRequest;
import cn.com.css.biz.dto.WorkflowLastRunVO;
import cn.com.css.biz.dto.WorkflowRunRequest;
import cn.com.css.biz.dto.WorkflowRunVO;
import cn.com.css.biz.dto.WorkflowSaveRequest;
import cn.com.css.biz.dto.WorkflowStepValidationVO;
import cn.com.css.biz.dto.WorkflowBindableVO;
import cn.com.css.biz.dto.WorkflowDifyAppVO;
import cn.com.css.biz.dto.WorkflowVO;
import cn.com.css.biz.entity.BizWorkflow;
import cn.com.css.biz.entity.BizWorkflowNodeLog;
import cn.com.css.biz.entity.BizWorkflowRun;
import cn.com.css.biz.entity.BizWorkflowStep;
import cn.com.css.biz.mapper.BizWorkflowMapper;
import cn.com.css.biz.mapper.BizWorkflowNodeLogMapper;
import cn.com.css.biz.mapper.BizWorkflowRunMapper;
import cn.com.css.biz.mapper.BizWorkflowStepMapper;
import cn.com.css.biz.service.WorkflowDesignService;
import cn.com.css.biz.service.WorkflowDifyBindingService;
import cn.com.css.biz.service.WorkflowService;
import cn.com.css.biz.workflow.WorkflowStepConverter;
import cn.com.css.biz.workflow.WorkflowStepValidator;
import cn.com.css.biz.workflow.dsl.WorkflowDefinition;
import cn.com.css.biz.workflow.dsl.WorkflowDslValidator;
import cn.com.css.biz.workflow.dsl.WorkflowEdge;
import cn.com.css.biz.workflow.dsl.WorkflowFailStrategy;
import cn.com.css.biz.workflow.dsl.WorkflowIssue;
import cn.com.css.biz.workflow.dsl.WorkflowLookup;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowStep;
import cn.com.css.biz.workflow.dsl.WorkflowValidation;
import cn.com.css.biz.workflow.engine.NodeDebugResult;
import cn.com.css.biz.workflow.engine.NodeTrace;
import cn.com.css.biz.workflow.engine.StepTrace;
import cn.com.css.biz.workflow.engine.WorkflowDebugState;
import cn.com.css.biz.workflow.engine.WorkflowExecutor;
import cn.com.css.biz.workflow.engine.WorkflowRunAsyncRunner;
import cn.com.css.biz.workflow.engine.WorkflowRunResult;
import cn.com.css.biz.workflow.trigger.WorkflowRunFinishedEvent;
import cn.com.css.common.exception.BizException;
import cn.com.css.common.tenant.TenantContext;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * {@link WorkflowService} 的默认实现。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class WorkflowServiceImpl implements WorkflowService {

    private static final DateTimeFormatter RUN_NO_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int RECENT_RUN_LIMIT = 50;
    /** 节点轨迹输入输出摘要上限：完整数据在运行追踪中，轨迹表只保留摘要 */
    private static final int NODE_LOG_SUMMARY_CHARS = 4000;

    private final BizWorkflowMapper workflowMapper;
    private final BizWorkflowRunMapper runMapper;
    private final BizWorkflowStepMapper stepMapper;
    private final BizWorkflowNodeLogMapper nodeLogMapper;
    private final WorkflowDslValidator validator;
    private final WorkflowStepValidator stepValidator;
    private final WorkflowExecutor executor;
    private final WorkflowRunAsyncRunner runRunner;
    private final WorkflowDesignService designService;
    private final WorkflowDifyBindingService difyBindingService;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public List<WorkflowVO> list() {
        Map<Long, WorkflowLastRunVO> lastRuns = runMapper.selectLastRuns().stream()
                .collect(Collectors.toMap(WorkflowLastRunVO::getWorkflowId, Function.identity(),
                        (left, right) -> left));
        return workflowMapper.selectList(new LambdaQueryWrapper<BizWorkflow>()
                        .orderByDesc(BizWorkflow::getUpdateTime)
                        .orderByDesc(BizWorkflow::getId))
                .stream().map(workflow -> {
                    WorkflowVO vo = toVO(workflow);
                    WorkflowLastRunVO lastRun = lastRuns.get(workflow.getId());
                    vo.setLastRunTime(lastRun == null ? null : lastRun.getLastRunTime());
                    vo.setRunCount(lastRun == null ? 0 : lastRun.getRunCount());
                    return vo;
                }).toList();
    }

    @Override
    public WorkflowBindableVO executionOptions(Long includeId) {
        List<WorkflowVO> difyFlows = list().stream()
                .filter(item -> BizWorkflow.ENGINE_DIFY.equalsIgnoreCase(item.getEngineType()))
                .toList();
        List<WorkflowDifyAppVO> liveApps = readLiveDifyApps();
        List<WorkflowVO> bindable = new ArrayList<>(liveApps == null
                ? difyFlows
                : difyFlows.stream()
                        .filter(item -> item.getDifyAppId() != null && liveApps.stream()
                                .anyMatch(app -> item.getDifyAppId().equals(app.getAppId())))
                        .toList());
        if (includeId != null && bindable.stream().noneMatch(item -> includeId.equals(item.getId()))) {
            BizWorkflow bound = workflowMapper.selectById(includeId);
            if (bound != null) {
                WorkflowVO stale = toVO(bound);
                stale.setStale(true);
                bindable.add(stale);
            }
        }

        WorkflowBindableVO result = new WorkflowBindableVO();
        result.setWorkflows(bindable);
        result.setUnboundApps(liveApps == null ? List.of() : liveApps.stream()
                .filter(app -> app.getBoundWorkflowId() == null)
                .toList());
        return result;
    }

    /** 工作流应用清单不可达时返回 null，由调用方回退到本地 Dify 流程。 */
    private List<WorkflowDifyAppVO> readLiveDifyApps() {
        try {
            return difyBindingService.listDifyApps();
        } catch (RuntimeException e) {
            log.warn("读取工作流应用清单失败，任务流程选项回退为本地 Dify 流程：{}", e.getMessage());
            return null;
        }
    }

    @Override
    public WorkflowVO detail(Long id) {
        BizWorkflow workflow = require(id);
        WorkflowVO vo = toVO(workflow);
        vo.setDefinition(readDefinition(workflow));
        vo.setSteps(readSteps(workflow).stream().map(WorkflowStepConverter::toVO).toList());
        return vo;
    }

    @Override
    public WorkflowValidation validate(Long id, WorkflowSaveRequest request) {
        WorkflowDefinition definition;
        Long currentId = id;
        if (request != null) {
            definition = toDefinition(request);
            if (currentId == null) {
                currentId = request.getId();
            }
        } else {
            BizWorkflow workflow = require(id);
            definition = readDefinition(workflow);
            currentId = id;
        }
        return validator.validate(definition, currentId, lookup());
    }

    @Transactional
    @Override
    public WorkflowVO create(WorkflowSaveRequest request) {
        if (request == null || request.getName() == null || request.getName().isBlank()) {
            throw new BizException("请填写流程名称");
        }
        String name = request.getName().trim();
        ensureNameAvailable(name, null);
        WorkflowDefinition definition = toDefinition(request);
        definition.setName(name);
        validateOrThrow(definition, null);

        BizWorkflow workflow = new BizWorkflow();
        workflow.setName(name);
        workflow.setDescription(definition.getDescription());
        workflow.setStatus(BizWorkflow.STATUS_DRAFT);
        workflow.setVersion("V1.0");
        workflow.setFailStrategy(defaultStrategy(definition));
        workflow.setNodeCount(definition.getNodes() == null ? 0 : definition.getNodes().size());
        workflow.setEdgeCount(definition.getEdges() == null ? 0 : definition.getEdges().size());
        workflow.setDefinitionJson(writeJson(definition));
        workflow.setCreatedBy(operator());
        workflow.setUpdatedBy(operator());
        workflow.setCreateTime(LocalDateTime.now());
        workflow.setUpdateTime(LocalDateTime.now());
        workflowMapper.insert(workflow);
        return detail(workflow.getId());
    }

    @Transactional
    @Override
    public WorkflowVO save(Long id, WorkflowSaveRequest request) {
        BizWorkflow workflow = require(id);
        if (BizWorkflow.STATUS_ENABLED.equals(workflow.getStatus())) {
            throw new BizException("流程已启用，请先停用后再编辑");
        }
        if (request == null) {
            throw new BizException("保存内容不能为空");
        }
        String name = request.getName() == null || request.getName().isBlank()
                ? workflow.getName() : request.getName().trim();
        ensureNameAvailable(name, id);
        WorkflowDefinition definition = toDefinition(request);
        definition.setName(name);
        validateOrThrow(definition, id);

        workflow.setName(name);
        workflow.setDescription(definition.getDescription());
        workflow.setVersion(bump(workflow.getVersion()));
        workflow.setFailStrategy(defaultStrategy(definition));
        workflow.setNodeCount(definition.getNodes() == null ? 0 : definition.getNodes().size());
        workflow.setEdgeCount(definition.getEdges() == null ? 0 : definition.getEdges().size());
        workflow.setDefinitionJson(writeJson(definition));
        workflow.setUpdatedBy(operator());
        workflow.setUpdateTime(LocalDateTime.now());
        workflowMapper.updateById(workflow);
        return detail(id);
    }

    @Transactional
    @Override
    public WorkflowVO publish(Long id) {
        // 发布涉及版本快照与步骤校验，统一由编排设计服务处理，避免两处口径不一致
        return designService.publish(id);
    }

    @Transactional
    @Override
    public WorkflowVO disable(Long id) {
        BizWorkflow workflow = require(id);
        if (!BizWorkflow.STATUS_ENABLED.equals(workflow.getStatus())) {
            throw new BizException("仅已启用流程可以停用");
        }
        workflow.setStatus(BizWorkflow.STATUS_DISABLED);
        workflow.setUpdatedBy(operator());
        workflow.setUpdateTime(LocalDateTime.now());
        workflowMapper.updateById(workflow);
        return detail(id);
    }

    @Override
    public WorkflowRunVO run(Long id, WorkflowRunRequest request) {
        BizWorkflow workflow = require(id);
        assertLocalEngine(workflow);
        WorkflowDefinition definition = readDefinition(workflow);
        List<WorkflowStep> steps = readSteps(workflow);
        validateRunnable(workflow, definition, steps);
        Map<String, Object> input = request == null || request.getInput() == null
                ? Map.of() : request.getInput();
        String triggerType = request == null || request.getTriggerType() == null
                || request.getTriggerType().isBlank() ? "MANUAL" : request.getTriggerType().trim();
        BizWorkflowRun run = newRun(workflow, definition, steps, input, LocalDateTime.now(), triggerType);
        run.setStatus(WorkflowRunResult.RUNNING);
        // 先落运行记录：步骤轨迹按 runId 落库，执行完成后回写终态
        runMapper.insert(run);
        WorkflowRunResult result;
        try {
            result = executeWorkflow(id, definition, steps, input, run.getRunNo());
        } catch (RuntimeException e) {
            result = failure(e);
        }
        applyResult(run, result);
        run.setEndTime(LocalDateTime.now());
        runMapper.updateById(run);
        persistNodeLogs(run, result.getStepTrace());
        return toRunVO(run);
    }

    /** DIFY 流程的定义和执行都在 Dify，本地引擎/任务自动触发不能静默执行旧 DSL。 */
    private void assertLocalEngine(BizWorkflow workflow) {
        if (BizWorkflow.ENGINE_DIFY.equalsIgnoreCase(workflow.getEngineType())) {
            throw new BizException("该流程已切换为 Dify 设计与执行，请在 Dify 编排页试运行；"
                    + "任务/事件自动触发桥接将在后续版本接入");
        }
    }

    @Override
    public WorkflowRunVO submitRun(Long id, WorkflowRunRequest request) {
        Map<String, Object> input = request == null || request.getInput() == null
                ? Map.of() : request.getInput();
        String triggerType = request == null || request.getTriggerType() == null
                || request.getTriggerType().isBlank() ? "MANUAL" : request.getTriggerType().trim();
        return submitRun(id, input, triggerType, null, null);
    }

    @Override
    public WorkflowRunVO submitRun(Long id, Map<String, Object> input, String triggerType,
                                   String bizType, Long bizId) {
        BizWorkflow workflow = require(id);
        assertLocalEngine(workflow);
        WorkflowDefinition definition = readDefinition(workflow);
        List<WorkflowStep> steps = readSteps(workflow);
        validateRunnable(workflow, definition, steps);
        Map<String, Object> safeInput = input == null ? Map.of() : input;
        String type = triggerType == null || triggerType.isBlank() ? "MANUAL" : triggerType.trim();
        BizWorkflowRun run = newRun(workflow, definition, steps, safeInput, LocalDateTime.now(), type);
        run.setBizType(bizType);
        run.setBizId(bizId);
        run.setStatus(WorkflowRunResult.RUNNING);
        runMapper.insert(run);

        Long runId = run.getId();
        String runNo = run.getRunNo();
        Long tenantId = TenantContext.get();
        // 后台线程没有请求上下文，提交时快照登录态，执行期间恢复，保证节点按发起人权限访问项目级资源
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean accepted = runRunner.submit(runId,
                () -> TenantContext.runAsNullable(tenantId, () -> withAuthentication(authentication,
                        () -> executeAsync(runId, runNo, id, definition, steps, safeInput, bizType, bizId))),
                () -> markRunTimeout(runId));
        if (!accepted) {
            run.setStatus(WorkflowRunResult.FAILED);
            run.setErrorMessage("执行队列已满，试运行未提交");
            run.setEndTime(LocalDateTime.now());
            run.setDurationMs(durationMs(run.getStartTime(), run.getEndTime()));
            updateRunIfRunning(run);
            publishFinished(run, null);
            throw new BizException("执行队列已满，请稍后重试");
        }
        return toRunVO(run);
    }

    @Override
    public WorkflowRunVO getRun(Long runId) {
        return toRunVO(requireRun(runId));
    }

    @Override
    public WorkflowRunVO cancelRun(Long runId) {
        BizWorkflowRun run = requireRun(runId);
        if (!WorkflowRunResult.RUNNING.equals(run.getStatus())) {
            throw new BizException("仅运行中的执行可以取消");
        }
        runRunner.cancel(runId);
        run.setStatus(WorkflowRunResult.CANCELLED);
        run.setErrorMessage("执行已取消");
        run.setEndTime(LocalDateTime.now());
        run.setDurationMs(durationMs(run.getStartTime(), run.getEndTime()));
        if (!updateRunIfRunning(run)) {
            throw new BizException("执行已结束，无法取消");
        }
        publishFinished(run, null);
        return toRunVO(run);
    }

    @EventListener(ApplicationReadyEvent.class)
    @Override
    public void recoverInterruptedRuns() {
        List<BizWorkflowRun> pending = TenantContext.platform(() -> runMapper.selectList(
                new LambdaQueryWrapper<BizWorkflowRun>()
                        .eq(BizWorkflowRun::getStatus, WorkflowRunResult.RUNNING)));
        int count = TenantContext.platform(() -> runMapper.update(null,
                new LambdaUpdateWrapper<BizWorkflowRun>()
                        .eq(BizWorkflowRun::getStatus, WorkflowRunResult.RUNNING)
                        .set(BizWorkflowRun::getStatus, WorkflowRunResult.INTERRUPTED)
                        .set(BizWorkflowRun::getErrorMessage, "服务重启，执行被中断")
                        .set(BizWorkflowRun::getEndTime, LocalDateTime.now())));
        if (count > 0) {
            log.warn("工作流启动自愈：{} 条运行中记录已置为已中断", count);
        }
        // 绑定业务的运行同步回写业务状态，避免业务侧长期停在运行中
        for (BizWorkflowRun run : pending) {
            publishFinished(run.getId(), run.getWorkflowId(), run.getBizType(), run.getBizId(),
                    WorkflowRunResult.INTERRUPTED, "服务重启，执行被中断", Map.of());
        }
    }

    /** 后台执行体：执行流程定义并把结果回写运行记录（仅当状态仍为运行中）。 */
    private void executeAsync(Long runId, String runNo, Long workflowId, WorkflowDefinition definition,
                              List<WorkflowStep> steps, Map<String, Object> input,
                              String bizType, Long bizId) {
        WorkflowRunResult result;
        try {
            result = executeWorkflow(workflowId, definition, steps, input, runNo);
        } catch (RuntimeException e) {
            result = failure(e);
        }
        BizWorkflowRun run = new BizWorkflowRun();
        run.setId(runId);
        applyResult(run, result);
        run.setEndTime(LocalDateTime.now());
        if (!updateRunIfRunning(run)) {
            log.info("工作流执行结果未回写：runId={}，记录已处于终态", runId);
            return;
        }
        persistNodeLogs(runId, runNo, workflowId, result.getStepTrace());
        publishFinished(runId, workflowId, bizType, bizId, result.getStatus(), result.getError(), result.getOutput());
    }

    /**
     * 按编排模式执行：步骤模式（pipeline_mode=STEP 且存在步骤）走有序步骤引擎，
     * 其余沿用图形编排引擎，保证历史流程行为不变。
     */
    private WorkflowRunResult executeWorkflow(Long workflowId, WorkflowDefinition definition,
                                              List<WorkflowStep> steps, Map<String, Object> input,
                                              String traceId) {
        if (steps != null && !steps.isEmpty()) {
            return executor.executeSteps(steps, input, traceId);
        }
        return executor.execute(definition, input, lookup(), workflowId);
    }

    /** 步骤轨迹落库：每步一条记录，供执行轨迹面板回放；落库失败不阻断运行结果。 */
    private void persistNodeLogs(BizWorkflowRun run, List<StepTrace> traces) {
        persistNodeLogs(run.getId(), run.getRunNo(), run.getWorkflowId(), traces);
    }

    private void persistNodeLogs(Long runId, String runNo, Long workflowId, List<StepTrace> traces) {
        if (traces == null || traces.isEmpty()) {
            return;
        }
        try {
            for (StepTrace trace : traces) {
                BizWorkflowNodeLog row = new BizWorkflowNodeLog();
                row.setRunId(runId);
                row.setTraceId(runNo);
                row.setWorkflowId(workflowId);
                row.setNodeCode(trace.getNodeCode());
                row.setNodeName(trace.getNodeName());
                row.setStepOrder(trace.getOrder());
                row.setStatus(trace.getStatus());
                row.setInputSummary(summary(trace.getInput()));
                row.setOutputSummary(summary(trace.getOutput()));
                row.setErrorMessage(trace.getError() == null || trace.getError().length() <= 500
                        ? trace.getError() : trace.getError().substring(0, 500));
                row.setDurationMs(trace.getDurationMs());
                row.setStartTime(LocalDateTime.ofInstant(
                        Instant.ofEpochMilli(trace.getStartEpochMs()), ZoneId.systemDefault()));
                row.setCreateTime(LocalDateTime.now());
                nodeLogMapper.insert(row);
            }
        } catch (RuntimeException e) {
            log.warn("节点执行轨迹落库失败：runId={}，{}", runId, e.getMessage());
        }
    }

    private String summary(Map<String, Object> data) {
        if (data == null || data.isEmpty()) {
            return null;
        }
        try {
            String json = objectMapper.writeValueAsString(data);
            return json.length() <= NODE_LOG_SUMMARY_CHARS ? json
                    : json.substring(0, NODE_LOG_SUMMARY_CHARS) + "…（已截断）";
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    /** 终态事件：把编排结果回写给触发方（任务执行轮次等），失败不影响主流程。 */
    private void publishFinished(BizWorkflowRun run, WorkflowRunResult result) {
        publishFinished(run.getId(), run.getWorkflowId(), run.getBizType(), run.getBizId(),
                run.getStatus(), run.getErrorMessage(), result == null ? Map.of() : result.getOutput());
    }

    private void publishFinished(Long runId, Long workflowId, String bizType, Long bizId,
                                 String status, String error, Map<String, Object> output) {
        if (bizType == null || bizType.isBlank() || bizId == null) {
            return;
        }
        try {
            eventPublisher.publishEvent(new WorkflowRunFinishedEvent(runId, workflowId, bizType, bizId,
                    status, error, output == null ? Map.of() : output));
        } catch (RuntimeException e) {
            log.warn("工作流终态事件处理失败：runId={}，{}", runId, e.getMessage());
        }
    }

    /** 整体超时回写：执行线程已被调度器中断，这里补记失败原因。 */
    private void markRunTimeout(Long runId) {
        TenantContext.platform(() -> {
            BizWorkflowRun run = runMapper.selectById(runId);
            if (run == null || !WorkflowRunResult.RUNNING.equals(run.getStatus())) {
                return;
            }
            run.setStatus(WorkflowRunResult.FAILED);
            run.setErrorMessage("执行超时（超过 " + runRunner.getRunTimeoutMs() + " ms），已终止");
            run.setEndTime(LocalDateTime.now());
            run.setDurationMs(durationMs(run.getStartTime(), run.getEndTime()));
            if (updateRunIfRunning(run)) {
                publishFinished(run, null);
            }
        });
    }

    /** 仅当记录仍处于运行中时回写，避免覆盖取消或超时等终态。 */
    private boolean updateRunIfRunning(BizWorkflowRun run) {
        return runMapper.update(run, new LambdaUpdateWrapper<BizWorkflowRun>()
                .eq(BizWorkflowRun::getId, run.getId())
                .eq(BizWorkflowRun::getStatus, WorkflowRunResult.RUNNING)) > 0;
    }

    private Long durationMs(LocalDateTime start, LocalDateTime end) {
        return start == null || end == null ? null : Duration.between(start, end).toMillis();
    }

    /** 在后台线程内恢复提交时的登录态，执行结束后还原，避免复用线程串用户。 */
    private void withAuthentication(Authentication authentication, Runnable action) {
        if (authentication == null) {
            action.run();
            return;
        }
        SecurityContext previous = SecurityContextHolder.getContext();
        SecurityContext current = SecurityContextHolder.createEmptyContext();
        current.setAuthentication(authentication);
        SecurityContextHolder.setContext(current);
        try {
            action.run();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    @Override
    public WorkflowRunVO debugRun(Long id, WorkflowDebugRunRequest request) {
        BizWorkflow workflow = require(id);
        assertLocalEngine(workflow);
        WorkflowDefinition definition = readDefinition(workflow);
        validateRunnable(workflow, definition, readSteps(workflow));
        Map<String, Object> input = request == null || request.getInput() == null
                ? Map.of() : request.getInput();
        Set<String> breakpoints = normalizeBreakpoints(request == null ? null : request.getBreakpoints());
        LocalDateTime startedAt = LocalDateTime.now();
        WorkflowRunResult result;
        try {
            result = executor.debugExecute(definition, input, lookup(), id, breakpoints);
        } catch (RuntimeException e) {
            result = failure(e);
        }
        BizWorkflowRun run = newRun(workflow, definition, List.of(), input, startedAt, "DEBUG");
        applyResult(run, result);
        run.setDefinitionJson(writeJson(definition));
        run.setBreakpointsJson(writeJson(new ArrayList<>(breakpoints)));
        run.setDebugStateJson(result.getState() == null ? null : writeJson(result.getState()));
        run.setPaused(result.isPaused() ? 1 : 0);
        run.setPendingNodeId(result.getPendingNodeId());
        run.setEndTime(result.isPaused() ? null : LocalDateTime.now());
        runMapper.insert(run);
        return toRunVO(run);
    }

    @Override
    public WorkflowRunVO debugResume(Long id, WorkflowDebugResumeRequest request) {
        BizWorkflow workflow = require(id);
        assertLocalEngine(workflow);
        if (request == null || request.getRunId() == null) {
            throw new BizException("请指定调试会话");
        }
        BizWorkflowRun run = runMapper.selectById(request.getRunId());
        if (run == null || !workflow.getId().equals(run.getWorkflowId())) {
            throw new BizException("调试会话不存在");
        }
        if (run.getPaused() == null || run.getPaused() == 0) {
            throw new BizException("调试会话已结束，无法继续执行");
        }
        WorkflowDefinition definition = readDebugDefinition(run);
        WorkflowDebugState state = readDebugState(run.getDebugStateJson());
        Map<String, Object> input = readMap(run.getInputJson());
        Set<String> breakpoints = readBreakpoints(run.getBreakpointsJson());
        if (run.getPendingNodeId() != null) {
            breakpoints.remove(run.getPendingNodeId());
        }
        WorkflowRunResult result;
        try {
            result = executor.debugResume(definition, input, lookup(), id, state, breakpoints);
        } catch (RuntimeException e) {
            result = failure(e);
        }
        applyResult(run, result);
        run.setBreakpointsJson(writeJson(new ArrayList<>(breakpoints)));
        run.setDebugStateJson(result.getState() == null ? "" : writeJson(result.getState()));
        run.setPaused(result.isPaused() ? 1 : 0);
        run.setPendingNodeId(result.getPendingNodeId() == null ? "" : result.getPendingNodeId());
        if (!result.isPaused()) {
            run.setEndTime(LocalDateTime.now());
        }
        runMapper.updateById(run);
        return toRunVO(run);
    }

    @Override
    public NodeDebugResult debugNode(Long id, WorkflowDebugNodeRequest request) {
        BizWorkflow workflow = require(id);
        assertLocalEngine(workflow);
        if (request == null || request.getNodeId() == null || request.getNodeId().isBlank()) {
            throw new BizException("请选择要调试的节点");
        }
        WorkflowDefinition definition = readDefinition(workflow);
        Map<String, Object> input = request.getInput() == null ? Map.of() : request.getInput();
        return executor.debugNode(definition, request.getNodeId().trim(), input, lookup(), id);
    }

    @Override
    public List<WorkflowRunVO> runs(Long id) {
        require(id);
        return runMapper.selectList(new LambdaQueryWrapper<BizWorkflowRun>()
                        .eq(BizWorkflowRun::getWorkflowId, id)
                        .orderByDesc(BizWorkflowRun::getId)
                        .last("LIMIT " + RECENT_RUN_LIMIT))
                .stream().map(this::toRunVO).toList();
    }

    // ============================================================
    // 内部方法
    // ============================================================
    private WorkflowDefinition toDefinition(WorkflowSaveRequest request) {
        WorkflowDefinition definition = new WorkflowDefinition();
        definition.setName(request.getName());
        definition.setDescription(request.getDescription());
        definition.setFailStrategy(request.getFailStrategy());
        definition.setNodes(request.getNodes() == null ? new ArrayList<WorkflowNode>() : request.getNodes());
        definition.setEdges(request.getEdges() == null ? new ArrayList<WorkflowEdge>() : request.getEdges());
        return definition;
    }

    private BizWorkflowRun newRun(BizWorkflow workflow, WorkflowDefinition definition, List<WorkflowStep> steps,
                                  Map<String, Object> input, LocalDateTime startedAt, String triggerType) {
        BizWorkflowRun run = new BizWorkflowRun();
        run.setWorkflowId(workflow.getId());
        run.setWorkflowName(workflow.getName());
        run.setWorkflowVersion(workflow.getVersion());
        run.setRunNo(runNo());
        run.setTriggerType(triggerType);
        run.setNodeCount(steps != null && !steps.isEmpty() ? steps.size()
                : definition.getNodes() == null ? 0 : definition.getNodes().size());
        run.setInputJson(writeJson(input));
        run.setOperator(operator());
        run.setStartTime(startedAt);
        run.setCreateTime(LocalDateTime.now());
        return run;
    }

    private void applyResult(BizWorkflowRun run, WorkflowRunResult result) {
        run.setStatus(result.getStatus());
        run.setDurationMs(result.getDurationMs());
        run.setOutputJson(writeJson(result.getOutput()));
        run.setTraceJson(writeJson(result.getTrace()));
        run.setErrorMessage(result.getError());
    }

    private WorkflowRunResult failure(RuntimeException e) {
        WorkflowRunResult result = new WorkflowRunResult();
        result.setStatus(WorkflowRunResult.FAILED);
        result.setError(e.getMessage() == null ? "流程执行失败" : e.getMessage());
        return result;
    }

    private Set<String> normalizeBreakpoints(List<String> values) {
        Set<String> result = new LinkedHashSet<>();
        if (values == null) {
            return result;
        }
        values.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .forEach(result::add);
        return result;
    }

    private Set<String> readBreakpoints(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashSet<>();
        }
        try {
            return new LinkedHashSet<>(objectMapper.readValue(json, new TypeReference<List<String>>() {
            }));
        } catch (JsonProcessingException e) {
            return new LinkedHashSet<>();
        }
    }

    private WorkflowDefinition readDebugDefinition(BizWorkflowRun run) {
        if (run.getDefinitionJson() == null || run.getDefinitionJson().isBlank()) {
            throw new BizException("调试定义快照缺失，无法继续执行");
        }
        try {
            return objectMapper.readValue(run.getDefinitionJson(), WorkflowDefinition.class);
        } catch (JsonProcessingException e) {
            throw new BizException("调试定义快照解析失败：" + e.getMessage());
        }
    }

    private WorkflowDebugState readDebugState(String json) {
        if (json == null || json.isBlank()) {
            throw new BizException("调试状态缺失，无法继续执行");
        }
        try {
            return objectMapper.readValue(json, WorkflowDebugState.class);
        } catch (JsonProcessingException e) {
            throw new BizException("调试状态解析失败：" + e.getMessage());
        }
    }

    private void validateOrThrow(WorkflowDefinition definition, Long currentId) {
        WorkflowValidation validation = validator.validate(definition, currentId, lookup());
        if (!validation.isValid()) {
            throw new BizException("流程 DSL 校验未通过：" + joinIssues(validation));
        }
    }

    /** 运行前校验：步骤模式校验步骤，图形模式沿用 DSL 校验。 */
    private void validateRunnable(BizWorkflow workflow, WorkflowDefinition definition, List<WorkflowStep> steps) {
        if (steps != null && !steps.isEmpty()) {
            WorkflowStepValidationVO validation = stepValidator.validate(steps);
            if (!validation.isValid()) {
                throw new BizException("步骤编排校验未通过：" + String.join("；", validation.getErrors()));
            }
            return;
        }
        validateOrThrow(definition, workflow.getId());
    }

    /** 读取步骤模式的步骤；图形模式返回空列表，执行链路保持原样。 */
    private List<WorkflowStep> readSteps(BizWorkflow workflow) {
        if (!BizWorkflow.MODE_STEP.equals(workflow.getPipelineMode())) {
            return List.of();
        }
        return stepMapper.selectList(new LambdaQueryWrapper<BizWorkflowStep>()
                        .eq(BizWorkflowStep::getWorkflowId, workflow.getId())
                        .orderByAsc(BizWorkflowStep::getStepOrder)
                        .orderByAsc(BizWorkflowStep::getId))
                .stream().map(entity -> WorkflowStepConverter.toDomain(entity, objectMapper)).toList();
    }

    private String joinIssues(WorkflowValidation validation) {
        return validation.getIssues().stream()
                .filter(issue -> WorkflowIssue.ERROR.equals(issue.getLevel()))
                .limit(5)
                .map(issue -> (issue.getNodeId() == null || issue.getNodeId().isBlank()
                        ? "" : "节点 " + issue.getNodeId() + "：") + issue.getMessage())
                .collect(Collectors.joining("；"));
    }

    private WorkflowLookup lookup() {
        return workflowId -> {
            BizWorkflow workflow = workflowMapper.selectById(workflowId);
            return workflow == null ? null : readDefinition(workflow);
        };
    }

    private String defaultStrategy(WorkflowDefinition definition) {
        WorkflowFailStrategy strategy = WorkflowFailStrategy.parse(definition.getFailStrategy(),
                WorkflowFailStrategy.ABORT);
        return strategy == null ? WorkflowFailStrategy.ABORT.name() : strategy.name();
    }

    private BizWorkflow require(Long id) {
        BizWorkflow workflow = id == null ? null : workflowMapper.selectById(id);
        if (workflow == null) {
            throw new BizException("工作流不存在");
        }
        return workflow;
    }

    private BizWorkflowRun requireRun(Long runId) {
        BizWorkflowRun run = runId == null ? null : runMapper.selectById(runId);
        if (run == null) {
            throw new BizException("运行记录不存在");
        }
        return run;
    }

    private void ensureNameAvailable(String name, Long id) {
        Long count = workflowMapper.selectCount(new LambdaQueryWrapper<BizWorkflow>()
                .eq(BizWorkflow::getName, name)
                .ne(id != null, BizWorkflow::getId, id));
        if (count != null && count > 0) {
            throw new BizException("流程名称已存在：" + name);
        }
    }

    private WorkflowVO toVO(BizWorkflow workflow) {
        WorkflowVO vo = new WorkflowVO();
        vo.setId(workflow.getId());
        vo.setName(workflow.getName());
        vo.setDescription(workflow.getDescription());
        vo.setStatus(workflow.getStatus());
        vo.setVersion(workflow.getVersion());
        vo.setPipelineMode(BizWorkflow.MODE_STEP.equals(workflow.getPipelineMode())
                ? BizWorkflow.MODE_STEP : BizWorkflow.MODE_DAG);
        vo.setEngineType(BizWorkflow.ENGINE_DIFY.equalsIgnoreCase(workflow.getEngineType())
                ? BizWorkflow.ENGINE_DIFY : BizWorkflow.ENGINE_LOCAL);
        vo.setDifyAppId(workflow.getDifyAppId());
        vo.setDifyReady(false);
        vo.setVersionNo(workflow.getVersionNo());
        vo.setPublishedAt(workflow.getPublishedAt());
        vo.setPublishedBy(workflow.getPublishedBy());
        vo.setFailStrategy(workflow.getFailStrategy());
        vo.setNodeCount(workflow.getNodeCount());
        vo.setEdgeCount(workflow.getEdgeCount());
        vo.setUpdatedBy(workflow.getUpdatedBy());
        vo.setUpdateTime(workflow.getUpdateTime());
        return vo;
    }

    private WorkflowRunVO toRunVO(BizWorkflowRun run) {
        WorkflowRunVO vo = new WorkflowRunVO();
        vo.setId(run.getId());
        vo.setRunNo(run.getRunNo());
        vo.setWorkflowId(run.getWorkflowId());
        vo.setWorkflowName(run.getWorkflowName());
        vo.setWorkflowVersion(run.getWorkflowVersion());
        vo.setStatus(run.getStatus());
        vo.setTriggerType(run.getTriggerType());
        vo.setOperator(run.getOperator());
        vo.setNodeCount(run.getNodeCount());
        vo.setDurationMs(run.getDurationMs());
        vo.setInput(readMap(run.getInputJson()));
        vo.setOutput(readMap(run.getOutputJson()));
        vo.setError(run.getErrorMessage());
        vo.setTrace(readTrace(run.getTraceJson()));
        vo.setPaused(run.getPaused() != null && run.getPaused() == 1);
        vo.setPendingNodeId(run.getPendingNodeId());
        vo.setStartTime(run.getStartTime());
        vo.setEndTime(run.getEndTime());
        vo.setCreateTime(run.getCreateTime());
        return vo;
    }

    private WorkflowDefinition readDefinition(BizWorkflow workflow) {
        if (workflow.getDefinitionJson() == null || workflow.getDefinitionJson().isBlank()) {
            return new WorkflowDefinition();
        }
        try {
            WorkflowDefinition definition = objectMapper.readValue(
                    workflow.getDefinitionJson(), WorkflowDefinition.class);
            definition.setName(workflow.getName());
            return definition;
        } catch (JsonProcessingException e) {
            throw new BizException("流程定义解析失败：" + e.getMessage());
        }
    }

    private Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (JsonProcessingException e) {
            return new LinkedHashMap<>();
        }
    }

    private List<NodeTrace> readTrace(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<NodeTrace>>() {
            });
        } catch (JsonProcessingException e) {
            return new ArrayList<>();
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new BizException("流程数据序列化失败：" + e.getMessage());
        }
    }

    private String runNo() {
        return "RUN-" + RUN_NO_TIME.format(LocalDateTime.now()) + "-"
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private String bump(String version) {
        if (version == null || !version.startsWith("V")) {
            return "V1.0";
        }
        String[] parts = version.substring(1).split("\\.");
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return "V" + major + "." + (minor + 1);
        } catch (NumberFormatException e) {
            return "V1.0";
        }
    }

    private String operator() {
        LoginUser user = CurrentUserHolder.getOrNull();
        if (user == null) {
            return "系统";
        }
        return user.getRealName() == null || user.getRealName().isBlank()
                ? user.getUsername() : user.getRealName();
    }
}
