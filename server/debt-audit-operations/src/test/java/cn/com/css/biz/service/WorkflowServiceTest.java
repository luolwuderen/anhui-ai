package cn.com.css.biz.service;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.WorkflowDebugNodeRequest;
import cn.com.css.biz.dto.WorkflowDebugResumeRequest;
import cn.com.css.biz.dto.WorkflowDebugRunRequest;
import cn.com.css.biz.dto.WorkflowRunRequest;
import cn.com.css.biz.dto.WorkflowRunVO;
import cn.com.css.biz.dto.WorkflowSaveRequest;
import cn.com.css.biz.dto.WorkflowBindableVO;
import cn.com.css.biz.dto.WorkflowVO;
import cn.com.css.biz.entity.BizWorkflow;
import cn.com.css.biz.entity.BizWorkflowRun;
import cn.com.css.biz.mapper.BizWorkflowMapper;
import cn.com.css.biz.mapper.BizWorkflowRunMapper;
import cn.com.css.biz.service.impl.WorkflowServiceImpl;
import cn.com.css.biz.workflow.dsl.WorkflowDefinition;
import cn.com.css.biz.workflow.dsl.WorkflowDslValidator;
import cn.com.css.biz.workflow.dsl.WorkflowIssue;
import cn.com.css.biz.workflow.dsl.WorkflowLookup;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.dsl.WorkflowValidation;
import cn.com.css.biz.workflow.engine.NodeDebugResult;
import cn.com.css.biz.workflow.engine.NodeTrace;
import cn.com.css.biz.workflow.engine.WorkflowDebugState;
import cn.com.css.biz.workflow.engine.WorkflowExecutor;
import cn.com.css.biz.workflow.engine.WorkflowRunAsyncRunner;
import cn.com.css.biz.workflow.engine.WorkflowRunResult;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@ExtendWith(MockitoExtension.class)
class WorkflowServiceTest {

    @Mock
    private BizWorkflowMapper workflowMapper;

    @Mock
    private BizWorkflowRunMapper runMapper;

    @Mock
    private cn.com.css.biz.mapper.BizWorkflowStepMapper stepMapper;

    @Mock
    private cn.com.css.biz.mapper.BizWorkflowNodeLogMapper nodeLogMapper;

    @Mock
    private WorkflowDslValidator validator;

    @Mock
    private cn.com.css.biz.workflow.WorkflowStepValidator stepValidator;

    @Mock
    private cn.com.css.biz.service.WorkflowDesignService designService;

    @Mock
    private WorkflowExecutor executor;

    @Mock
    private WorkflowRunAsyncRunner runRunner;

    @Mock
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @Mock
    private WorkflowDifyBindingService difyBindingService;

    private WorkflowService service;

    @BeforeEach
    void setUp() {
        // 纯 Mockito 单测没有 MyBatis 启动流程，需手动初始化实体的列缓存供 Lambda 条件构造
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                BizWorkflowRun.class);
        service = new WorkflowServiceImpl(workflowMapper, runMapper, stepMapper, nodeLogMapper, validator,
                stepValidator, executor, runRunner, designService, difyBindingService, new ObjectMapper(),
                eventPublisher);
    }

    @Test
    @DisplayName("新建流程：DSL 校验通过后落库并返回草稿版本")
    void createPersistsDraft() {
        when(workflowMapper.selectCount(any())).thenReturn(0L);
        when(validator.validate(any(WorkflowDefinition.class), isNull(), any(WorkflowLookup.class)))
                .thenReturn(valid());
        AtomicReference<BizWorkflow> saved = new AtomicReference<>();
        when(workflowMapper.insert(any(BizWorkflow.class))).thenAnswer(invocation -> {
            BizWorkflow workflow = invocation.getArgument(0);
            workflow.setId(1L);
            saved.set(workflow);
            return 1;
        });
        when(workflowMapper.selectById(1L)).thenAnswer(invocation -> saved.get());

        WorkflowVO vo = service.create(request("标准审核流程"));

        assertThat(vo.getId()).isEqualTo(1L);
        assertThat(vo.getStatus()).isEqualTo(BizWorkflow.STATUS_DRAFT);
        assertThat(vo.getVersion()).isEqualTo("V1.0");
        assertThat(vo.getNodeCount()).isEqualTo(2);
        assertThat(vo.getDefinition().getNodes()).hasSize(2);
        assertThat(saved.get().getDefinitionJson()).contains("\"n1\"");
    }

    @Test
    @DisplayName("新建流程：DSL 校验不通过时阻断保存")
    void createRejectsInvalidDsl() {
        when(workflowMapper.selectCount(any())).thenReturn(0L);
        WorkflowIssue issue = WorkflowIssue.error("DSL_NODES_EMPTY", "流程至少需要一个节点", null);
        WorkflowValidation invalid = new WorkflowValidation();
        invalid.setValid(false);
        invalid.setIssues(List.of(issue));
        when(validator.validate(any(WorkflowDefinition.class), isNull(), any(WorkflowLookup.class)))
                .thenReturn(invalid);

        assertThatThrownBy(() -> service.create(request("非法流程")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("DSL 校验未通过")
                .hasMessageContaining("流程至少需要一个节点");
        verify(workflowMapper, never()).insert(any(BizWorkflow.class));
    }

    @Test
    @DisplayName("已启用流程不可编辑")
    void enabledWorkflowCannotBeSaved() {
        BizWorkflow workflow = new BizWorkflow();
        workflow.setId(3L);
        workflow.setName("标准审核流程");
        workflow.setStatus(BizWorkflow.STATUS_ENABLED);
        when(workflowMapper.selectById(3L)).thenReturn(workflow);

        assertThatThrownBy(() -> service.save(3L, request("标准审核流程")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请先停用");
    }

    @Test
    @DisplayName("任务可选流程：只保留应用仍存在的 Dify 流程，已删除应用的绑定项回显并标记失效")
    void listBindableKeepsOnlyLiveDifyApps() {
        BizWorkflow alive = workflow(11L);
        alive.setEngineType(BizWorkflow.ENGINE_DIFY);
        alive.setDifyAppId("app-alive");
        BizWorkflow removed = workflow(12L);
        removed.setEngineType(BizWorkflow.ENGINE_DIFY);
        removed.setDifyAppId("app-removed");
        BizWorkflow local = workflow(13L);
        local.setEngineType(BizWorkflow.ENGINE_LOCAL);
        when(workflowMapper.selectList(any())).thenReturn(List.of(alive, removed, local));
        when(runMapper.selectLastRuns()).thenReturn(List.of());
        cn.com.css.biz.dto.WorkflowDifyAppVO app = new cn.com.css.biz.dto.WorkflowDifyAppVO();
        app.setAppId("app-alive");
        when(difyBindingService.listDifyApps()).thenReturn(List.of(app));
        when(workflowMapper.selectById(12L)).thenReturn(removed);

        WorkflowBindableVO result = service.executionOptions(12L);

        assertThat(result.getWorkflows()).extracting(WorkflowVO::getId).containsExactly(11L, 12L);
        assertThat(result.getWorkflows().get(1).getStale()).isTrue();
        assertThat(result.getWorkflows().get(0).getStale()).isNull();
        // 测试数据未标注占用关系，应用按「未接入」返回
        assertThat(result.getUnboundApps()).extracting(cn.com.css.biz.dto.WorkflowDifyAppVO::getAppId)
                .containsExactly("app-alive");
    }

    @Test
    @DisplayName("任务可选流程：返回尚未接入本地台账的工作流应用")
    void executionOptionsListsUnboundApps() {
        BizWorkflow alive = workflow(31L);
        alive.setEngineType(BizWorkflow.ENGINE_DIFY);
        alive.setDifyAppId("app-alive");
        when(workflowMapper.selectList(any())).thenReturn(List.of(alive));
        when(runMapper.selectLastRuns()).thenReturn(List.of());
        cn.com.css.biz.dto.WorkflowDifyAppVO bound = new cn.com.css.biz.dto.WorkflowDifyAppVO();
        bound.setAppId("app-alive");
        bound.setName("已接入应用");
        bound.setBoundWorkflowId(31L);
        cn.com.css.biz.dto.WorkflowDifyAppVO fresh = new cn.com.css.biz.dto.WorkflowDifyAppVO();
        fresh.setAppId("app-new");
        fresh.setName("新建应用");
        when(difyBindingService.listDifyApps()).thenReturn(List.of(bound, fresh));

        WorkflowBindableVO result = service.executionOptions(null);

        assertThat(result.getWorkflows()).extracting(WorkflowVO::getId).containsExactly(31L);
        assertThat(result.getUnboundApps()).extracting(cn.com.css.biz.dto.WorkflowDifyAppVO::getAppId)
                .containsExactly("app-new");
    }

    @Test
    @DisplayName("任务可选流程：工作流应用清单不可达时回退为全部 Dify 流程")
    void listBindableFallsBackWhenDifyUnavailable() {
        BizWorkflow dify = workflow(21L);
        dify.setEngineType(BizWorkflow.ENGINE_DIFY);
        dify.setDifyAppId("app-any");
        BizWorkflow local = workflow(22L);
        local.setEngineType(BizWorkflow.ENGINE_LOCAL);
        when(workflowMapper.selectList(any())).thenReturn(List.of(dify, local));
        when(runMapper.selectLastRuns()).thenReturn(List.of());
        when(difyBindingService.listDifyApps()).thenThrow(new BizException("Dify 控制台会话不可用"));

        WorkflowBindableVO result = service.executionOptions(null);

        assertThat(result.getWorkflows()).extracting(WorkflowVO::getId).containsExactly(21L);
        assertThat(result.getUnboundApps()).isEmpty();
    }

    @Test
    @DisplayName("试运行：执行结果与节点追踪落库")
    void runPersistsResultAndTrace() {
        BizWorkflow workflow = workflow(5L);
        when(workflowMapper.selectById(5L)).thenReturn(workflow);
        when(validator.validate(any(WorkflowDefinition.class), eq(5L), any(WorkflowLookup.class)))
                .thenReturn(valid());

        NodeTrace trace = new NodeTrace();
        trace.setNodeId("n1");
        trace.setStatus(NodeTrace.SUCCESS);
        WorkflowRunResult result = new WorkflowRunResult();
        result.setStatus(WorkflowRunResult.SUCCESS);
        result.setTrace(new ArrayList<>(List.of(trace)));
        result.setOutput(Map.of("nodeId", "n1"));
        result.setDurationMs(12L);
        when(executor.execute(any(WorkflowDefinition.class), anyMap(), any(WorkflowLookup.class), eq(5L)))
                .thenReturn(result);
        when(runMapper.insert(any(BizWorkflowRun.class))).thenAnswer(invocation -> {
            BizWorkflowRun run = invocation.getArgument(0);
            run.setId(11L);
            return 1;
        });

        WorkflowRunVO vo = service.run(5L, new WorkflowRunRequest());

        assertThat(vo.getId()).isEqualTo(11L);
        assertThat(vo.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(vo.getRunNo()).startsWith("RUN-");
        assertThat(vo.getTrace()).hasSize(1);
        assertThat(vo.getTrace().get(0).getNodeId()).isEqualTo("n1");
        assertThat(vo.getOutput()).containsEntry("nodeId", "n1");
        verify(runMapper).insert(any(BizWorkflowRun.class));
    }

    @Test
    @DisplayName("断点调试：暂停时保存调试快照、断点与流程定义")
    void debugRunPersistsPausedSnapshot() {
        BizWorkflow workflow = workflow(6L);
        when(workflowMapper.selectById(6L)).thenReturn(workflow);
        when(validator.validate(any(WorkflowDefinition.class), eq(6L), any(WorkflowLookup.class)))
                .thenReturn(valid());

        WorkflowDebugState state = new WorkflowDebugState();
        state.setNodeStates(Map.of("n1", "SUCCESS"));
        WorkflowRunResult paused = new WorkflowRunResult();
        paused.setStatus(WorkflowRunResult.PAUSED);
        paused.setPaused(true);
        paused.setPendingNodeId("n2");
        paused.setState(state);
        paused.setTrace(new ArrayList<>());
        when(executor.debugExecute(any(WorkflowDefinition.class), anyMap(), any(WorkflowLookup.class),
                eq(6L), any())).thenReturn(paused);
        when(runMapper.insert(any(BizWorkflowRun.class))).thenAnswer(invocation -> {
            BizWorkflowRun run = invocation.getArgument(0);
            run.setId(21L);
            return 1;
        });

        WorkflowDebugRunRequest request = new WorkflowDebugRunRequest();
        request.setInput(Map.of("projectId", 9));
        request.setBreakpoints(List.of("n2", " "));
        WorkflowRunVO vo = service.debugRun(6L, request);

        assertThat(vo.getId()).isEqualTo(21L);
        assertThat(vo.getStatus()).isEqualTo(WorkflowRunResult.PAUSED);
        assertThat(vo.getPaused()).isTrue();
        assertThat(vo.getPendingNodeId()).isEqualTo("n2");
        assertThat(vo.getTriggerType()).isEqualTo("DEBUG");

        ArgumentCaptor<BizWorkflowRun> captor = ArgumentCaptor.forClass(BizWorkflowRun.class);
        verify(runMapper).insert(captor.capture());
        BizWorkflowRun saved = captor.getValue();
        assertThat(saved.getDefinitionJson()).contains("\"n1\"");
        assertThat(saved.getBreakpointsJson()).contains("n2").doesNotContain(" ");
        assertThat(saved.getDebugStateJson()).contains("SUCCESS");
        assertThat(saved.getPaused()).isEqualTo(1);
        assertThat(saved.getEndTime()).isNull();
    }

    @Test
    @DisplayName("继续调试：移除当前断点并从状态快照恢复执行")
    void debugResumeRemovesPendingBreakpoint() {
        BizWorkflowRun run = new BizWorkflowRun();
        run.setId(21L);
        run.setWorkflowId(6L);
        run.setPaused(1);
        run.setPendingNodeId("n2");
        run.setInputJson("{\"projectId\":9}");
        run.setDefinitionJson("{\"nodes\":[{\"id\":\"n1\",\"type\":\"input\"},"
                + "{\"id\":\"n2\",\"type\":\"output\"}],"
                + "\"edges\":[{\"from\":\"n1\",\"to\":\"n2\"}],\"failStrategy\":\"ABORT\"}");
        run.setBreakpointsJson("[\"n2\"]");
        run.setDebugStateJson("{\"nodeStates\":{\"n1\":\"SUCCESS\"},"
                + "\"edgeStates\":{\"n1->n2\":\"PENDING\"},\"outputs\":{\"n1\":{\"nodeId\":\"n1\"}},"
                + "\"traces\":[],\"tracedNodes\":[\"n1\"],\"elapsedMs\":12}");
        when(workflowMapper.selectById(6L)).thenReturn(workflow(6L));
        when(runMapper.selectById(21L)).thenReturn(run);

        WorkflowRunResult done = new WorkflowRunResult();
        done.setStatus(WorkflowRunResult.SUCCESS);
        done.setTrace(new ArrayList<>());
        done.setOutput(Map.of("nodeId", "n2"));
        when(executor.debugResume(any(WorkflowDefinition.class), anyMap(), any(WorkflowLookup.class),
                eq(6L), any(WorkflowDebugState.class), any())).thenReturn(done);

        WorkflowDebugResumeRequest request = new WorkflowDebugResumeRequest();
        request.setRunId(21L);
        WorkflowRunVO vo = service.debugResume(6L, request);

        assertThat(vo.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(vo.getPaused()).isFalse();
        assertThat(vo.getOutput()).containsEntry("nodeId", "n2");
        verify(executor).debugResume(any(WorkflowDefinition.class), anyMap(), any(WorkflowLookup.class),
                eq(6L), any(WorkflowDebugState.class),
                argThat(breakpoints -> !breakpoints.contains("n2")));
        verify(runMapper).updateById(run);
        assertThat(run.getPaused()).isZero();
        assertThat(run.getBreakpointsJson()).doesNotContain("n2");
    }

    @Test
    @DisplayName("单节点调试：返回节点追踪与输出")
    void debugNodeReturnsTraceAndOutput() {
        when(workflowMapper.selectById(7L)).thenReturn(workflow(7L));
        NodeTrace trace = new NodeTrace();
        trace.setNodeId("n1");
        trace.setStatus(NodeTrace.SUCCESS);
        NodeDebugResult nodeResult = new NodeDebugResult();
        nodeResult.setTrace(trace);
        nodeResult.setOutput(Map.of("nodeId", "n1"));
        when(executor.debugNode(any(WorkflowDefinition.class), eq("n1"), anyMap(),
                any(WorkflowLookup.class), eq(7L))).thenReturn(nodeResult);

        WorkflowDebugNodeRequest request = new WorkflowDebugNodeRequest();
        request.setNodeId("n1");
        request.setInput(Map.of("projectId", 1));
        NodeDebugResult result = service.debugNode(7L, request);

        assertThat(result.getTrace().getNodeId()).isEqualTo("n1");
        assertThat(result.getOutput()).containsEntry("nodeId", "n1");
    }

    @Test
    @DisplayName("异步试运行：提交即落运行中记录并立即返回，不阻塞调用线程")
    void submitRunReturnsRunningImmediately() {
        when(workflowMapper.selectById(5L)).thenReturn(workflow(5L));
        when(validator.validate(any(WorkflowDefinition.class), eq(5L), any(WorkflowLookup.class)))
                .thenReturn(valid());
        AtomicReference<BizWorkflowRun> inserted = captureInsert(31L);
        when(runRunner.submit(eq(31L), any(Runnable.class), any(Runnable.class))).thenReturn(true);

        WorkflowRunVO vo = service.submitRun(5L, new WorkflowRunRequest());

        assertThat(vo.getId()).isEqualTo(31L);
        assertThat(vo.getStatus()).isEqualTo(WorkflowRunResult.RUNNING);
        assertThat(vo.getRunNo()).startsWith("RUN-");
        assertThat(vo.getEndTime()).isNull();
        assertThat(vo.getDurationMs()).isNull();
        assertThat(inserted.get().getStatus()).isEqualTo(WorkflowRunResult.RUNNING);
        assertThat(inserted.get().getStartTime()).isNotNull();
        verify(executor, never()).execute(any(), anyMap(), any(), any());
    }

    @Test
    @DisplayName("DIFY 引擎：本地运行与调试入口统一拦截，不执行旧 DSL")
    void difyWorkflowRejectsAllLocalExecutionEntries() {
        BizWorkflow workflow = workflow(9L);
        workflow.setEngineType(BizWorkflow.ENGINE_DIFY);
        when(workflowMapper.selectById(9L)).thenReturn(workflow);

        WorkflowRunRequest runRequest = new WorkflowRunRequest();
        assertThatThrownBy(() -> service.run(9L, runRequest))
                .isInstanceOf(BizException.class).hasMessageContaining("Dify 设计与执行");
        assertThatThrownBy(() -> service.submitRun(9L, runRequest))
                .isInstanceOf(BizException.class).hasMessageContaining("Dify 设计与执行");
        assertThatThrownBy(() -> service.submitRun(9L, Map.of(), "MANUAL", null, null))
                .isInstanceOf(BizException.class).hasMessageContaining("Dify 设计与执行");
        assertThatThrownBy(() -> service.debugRun(9L, new WorkflowDebugRunRequest()))
                .isInstanceOf(BizException.class).hasMessageContaining("Dify 设计与执行");
        assertThatThrownBy(() -> service.debugResume(9L, new WorkflowDebugResumeRequest()))
                .isInstanceOf(BizException.class).hasMessageContaining("Dify 设计与执行");
        assertThatThrownBy(() -> service.debugNode(9L, new WorkflowDebugNodeRequest()))
                .isInstanceOf(BizException.class).hasMessageContaining("Dify 设计与执行");

        org.mockito.Mockito.verifyNoInteractions(executor, runRunner, runMapper);
    }

    @Test
    @DisplayName("异步试运行：后台执行完成后回写终态、追踪与耗时")
    void submitRunWritesBackResult() {
        when(workflowMapper.selectById(5L)).thenReturn(workflow(5L));
        when(validator.validate(any(WorkflowDefinition.class), eq(5L), any(WorkflowLookup.class)))
                .thenReturn(valid());
        captureInsert(32L);
        AtomicReference<Runnable> task = new AtomicReference<>();
        when(runRunner.submit(eq(32L), any(Runnable.class), any(Runnable.class))).thenAnswer(invocation -> {
            task.set(invocation.getArgument(1));
            return true;
        });
        NodeTrace trace = new NodeTrace();
        trace.setNodeId("n1");
        trace.setStatus(NodeTrace.SUCCESS);
        WorkflowRunResult result = new WorkflowRunResult();
        result.setStatus(WorkflowRunResult.SUCCESS);
        result.setTrace(new ArrayList<>(List.of(trace)));
        result.setOutput(Map.of("nodeId", "n1"));
        result.setDurationMs(36L);
        when(executor.execute(any(WorkflowDefinition.class), anyMap(), any(WorkflowLookup.class), eq(5L)))
                .thenReturn(result);
        when(runMapper.update(any(BizWorkflowRun.class), any())).thenReturn(1);

        service.submitRun(5L, new WorkflowRunRequest());
        task.get().run();

        ArgumentCaptor<BizWorkflowRun> captor = ArgumentCaptor.forClass(BizWorkflowRun.class);
        verify(runMapper).update(captor.capture(), any());
        BizWorkflowRun updated = captor.getValue();
        assertThat(updated.getId()).isEqualTo(32L);
        assertThat(updated.getStatus()).isEqualTo(WorkflowRunResult.SUCCESS);
        assertThat(updated.getDurationMs()).isEqualTo(36L);
        assertThat(updated.getOutputJson()).contains("n1");
        assertThat(updated.getTraceJson()).contains("SUCCESS");
        assertThat(updated.getEndTime()).isNotNull();
    }

    @Test
    @DisplayName("异步试运行：后台执行体继承提交时的登录态")
    void submitRunKeepsAuthentication() {
        when(workflowMapper.selectById(5L)).thenReturn(workflow(5L));
        when(validator.validate(any(WorkflowDefinition.class), eq(5L), any(WorkflowLookup.class)))
                .thenReturn(valid());
        captureInsert(35L);
        AtomicReference<Runnable> task = new AtomicReference<>();
        when(runRunner.submit(eq(35L), any(Runnable.class), any(Runnable.class))).thenAnswer(invocation -> {
            task.set(invocation.getArgument(1));
            return true;
        });
        AtomicReference<String> username = new AtomicReference<>();
        when(executor.execute(any(WorkflowDefinition.class), anyMap(), any(WorkflowLookup.class), eq(5L)))
                .thenAnswer(invocation -> {
                    LoginUser user = CurrentUserHolder.getOrNull();
                    username.set(user == null ? null : user.getUsername());
                    WorkflowRunResult result = new WorkflowRunResult();
                    result.setStatus(WorkflowRunResult.SUCCESS);
                    result.setTrace(new ArrayList<>());
                    result.setOutput(new LinkedHashMap<>());
                    return result;
                });
        when(runMapper.update(any(BizWorkflowRun.class), any())).thenReturn(1);
        LoginUser loginUser = new LoginUser(9L, "auditor", "李四", 1L,
                new ArrayList<>(List.of("AUDITOR")), new ArrayList<>());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, List.of()));
        try {
            service.submitRun(5L, new WorkflowRunRequest());
            task.get().run();
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertThat(username.get()).isEqualTo("auditor");
        assertThat(CurrentUserHolder.getOrNull()).isNull();
    }

    @Test
    @DisplayName("异步试运行：执行队列已满时标记失败并提示稍后重试")
    void submitRunRejectedWhenQueueFull() {
        when(workflowMapper.selectById(5L)).thenReturn(workflow(5L));
        when(validator.validate(any(WorkflowDefinition.class), eq(5L), any(WorkflowLookup.class)))
                .thenReturn(valid());
        captureInsert(33L);
        when(runRunner.submit(eq(33L), any(Runnable.class), any(Runnable.class))).thenReturn(false);
        when(runMapper.update(any(BizWorkflowRun.class), any())).thenReturn(1);

        assertThatThrownBy(() -> service.submitRun(5L, new WorkflowRunRequest()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("执行队列已满");

        ArgumentCaptor<BizWorkflowRun> captor = ArgumentCaptor.forClass(BizWorkflowRun.class);
        verify(runMapper).update(captor.capture(), any());
        assertThat(captor.getValue().getStatus()).isEqualTo(WorkflowRunResult.FAILED);
        assertThat(captor.getValue().getErrorMessage()).contains("队列已满");
    }

    @Test
    @DisplayName("异步试运行：整体超时回写失败原因")
    void submitRunMarksTimeout() {
        when(workflowMapper.selectById(5L)).thenReturn(workflow(5L));
        when(validator.validate(any(WorkflowDefinition.class), eq(5L), any(WorkflowLookup.class)))
                .thenReturn(valid());
        BizWorkflowRun stored = runningRun(34L, 5L);
        when(runMapper.insert(any(BizWorkflowRun.class))).thenAnswer(invocation -> {
            BizWorkflowRun run = invocation.getArgument(0);
            run.setId(34L);
            stored.setStartTime(run.getStartTime());
            return 1;
        });
        AtomicReference<Runnable> onTimeout = new AtomicReference<>();
        when(runRunner.submit(eq(34L), any(Runnable.class), any(Runnable.class))).thenAnswer(invocation -> {
            onTimeout.set(invocation.getArgument(2));
            return true;
        });
        when(runRunner.getRunTimeoutMs()).thenReturn(1800000L);
        when(runMapper.selectById(34L)).thenReturn(stored);
        when(runMapper.update(any(BizWorkflowRun.class), any())).thenReturn(1);

        service.submitRun(5L, new WorkflowRunRequest());
        onTimeout.get().run();

        ArgumentCaptor<BizWorkflowRun> captor = ArgumentCaptor.forClass(BizWorkflowRun.class);
        verify(runMapper).update(captor.capture(), any());
        assertThat(captor.getValue().getStatus()).isEqualTo(WorkflowRunResult.FAILED);
        assertThat(captor.getValue().getErrorMessage()).contains("执行超时");
        assertThat(captor.getValue().getEndTime()).isNotNull();
    }

    @Test
    @DisplayName("取消执行：中断后台任务并落库为已取消")
    void cancelRunningRunMarksCancelled() {
        BizWorkflowRun run = runningRun(41L, 5L);
        when(runMapper.selectById(41L)).thenReturn(run);
        when(runRunner.cancel(41L)).thenReturn(true);
        when(runMapper.update(any(BizWorkflowRun.class), any())).thenReturn(1);

        WorkflowRunVO vo = service.cancelRun(41L);

        assertThat(vo.getStatus()).isEqualTo(WorkflowRunResult.CANCELLED);
        assertThat(vo.getError()).contains("已取消");
        assertThat(vo.getEndTime()).isNotNull();
        verify(runRunner).cancel(41L);
    }

    @Test
    @DisplayName("取消执行：已结束的运行不可取消")
    void cancelFinishedRunRejected() {
        BizWorkflowRun run = runningRun(42L, 5L);
        run.setStatus(WorkflowRunResult.SUCCESS);
        when(runMapper.selectById(42L)).thenReturn(run);

        assertThatThrownBy(() -> service.cancelRun(42L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅运行中的执行可以取消");
        verify(runRunner, never()).cancel(42L);
    }

    @Test
    @DisplayName("启动自愈：遗留运行中记录统一置为已中断")
    void recoverInterruptedRunsMarksInterrupted() {
        when(runMapper.update(isNull(), any())).thenReturn(2);

        service.recoverInterruptedRuns();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<BizWorkflowRun>>
                captor = ArgumentCaptor.forClass(
                        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class);
        verify(runMapper).update(isNull(), captor.capture());
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<BizWorkflowRun> wrapper =
                captor.getValue();
        assertThat(wrapper.getSqlSegment()).contains("status");
        assertThat(wrapper.getSqlSet()).contains("status");
        assertThat(wrapper.getParamNameValuePairs().values())
                .contains(WorkflowRunResult.INTERRUPTED, "服务重启，执行被中断");
    }

    private AtomicReference<BizWorkflowRun> captureInsert(Long runId) {
        AtomicReference<BizWorkflowRun> holder = new AtomicReference<>();
        when(runMapper.insert(any(BizWorkflowRun.class))).thenAnswer(invocation -> {
            BizWorkflowRun run = invocation.getArgument(0);
            run.setId(runId);
            holder.set(run);
            return 1;
        });
        return holder;
    }

    private BizWorkflowRun runningRun(Long runId, Long workflowId) {
        BizWorkflowRun run = new BizWorkflowRun();
        run.setId(runId);
        run.setWorkflowId(workflowId);
        run.setWorkflowName("标准审核流程");
        run.setRunNo("RUN-20261216100000-001");
        run.setStatus(WorkflowRunResult.RUNNING);
        run.setStartTime(java.time.LocalDateTime.now().minusSeconds(3));
        run.setNodeCount(2);
        return run;
    }

    private WorkflowSaveRequest request(String name) {
        WorkflowSaveRequest request = new WorkflowSaveRequest();
        request.setName(name);
        request.setDescription("测试流程");
        request.setFailStrategy("ABORT");
        request.setNodes(new ArrayList<>(List.of(node("n1", WorkflowNodeTypes.INPUT),
                node("n2", WorkflowNodeTypes.OUTPUT))));
        request.setEdges(new ArrayList<>());
        return request;
    }

    private WorkflowNode node(String id, String type) {
        WorkflowNode node = new WorkflowNode();
        node.setId(id);
        node.setType(type);
        node.setName(id);
        node.setConfig(new LinkedHashMap<>());
        return node;
    }

    private WorkflowValidation valid() {
        WorkflowValidation validation = new WorkflowValidation();
        validation.setValid(true);
        return validation;
    }

    private BizWorkflow workflow(Long id) {
        BizWorkflow workflow = new BizWorkflow();
        workflow.setId(id);
        workflow.setName("标准审核流程");
        workflow.setVersion("V1.0");
        workflow.setStatus(BizWorkflow.STATUS_DRAFT);
        workflow.setDefinitionJson("{\"nodes\":[{\"id\":\"n1\",\"type\":\"input\"}],"
                + "\"edges\":[],\"failStrategy\":\"ABORT\"}");
        return workflow;
    }
}
