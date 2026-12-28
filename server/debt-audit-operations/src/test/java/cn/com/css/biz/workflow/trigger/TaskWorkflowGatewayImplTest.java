package cn.com.css.biz.workflow.trigger;

import cn.com.css.biz.dto.WorkflowRunVO;
import cn.com.css.biz.entity.BizWorkflow;
import cn.com.css.biz.mapper.BizWorkflowDifyRunMapper;
import cn.com.css.biz.mapper.BizWorkflowMapper;
import cn.com.css.biz.service.DifyWorkflowService;
import cn.com.css.biz.service.WorkflowDifyBindingService;
import cn.com.css.biz.service.WorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TaskWorkflowGatewayImplTest {

    private WorkflowService workflowService;
    private BizWorkflowMapper workflowMapper;
    private WorkflowDifyBindingService bindingService;
    private DifyWorkflowService difyWorkflowService;
    private BizWorkflowDifyRunMapper difyRunMapper;
    private TaskWorkflowGatewayImpl gateway;

    @BeforeEach
    void setUp() {
        workflowService = mock(WorkflowService.class);
        workflowMapper = mock(BizWorkflowMapper.class);
        bindingService = mock(WorkflowDifyBindingService.class);
        difyWorkflowService = mock(DifyWorkflowService.class);
        difyRunMapper = mock(BizWorkflowDifyRunMapper.class);
        gateway = new TaskWorkflowGatewayImpl(workflowService, workflowMapper, bindingService,
                difyWorkflowService, difyRunMapper);
    }

    @Test
    @DisplayName("DIFY 流程提交到 Dify 任务桥接并返回 dify_run 主键")
    void submitDifyWorkflow() {
        BizWorkflow workflow = new BizWorkflow();
        workflow.setId(34L);
        workflow.setEngineType(BizWorkflow.ENGINE_DIFY);
        when(workflowMapper.selectById(34L)).thenReturn(workflow);
        when(difyWorkflowService.submitTaskRun(eq(34L), any(), eq("TASK_RUN_PROJECT"), eq(83L)))
                .thenReturn(9L);

        Long runId = gateway.submit(34L, Map.of("projectId", 15), "TASK_RUN_PROJECT", 83L);

        assertThat(runId).isEqualTo(9L);
        verify(difyWorkflowService).submitTaskRun(34L, Map.of("projectId", 15),
                "TASK_RUN_PROJECT", 83L);
        verifyNoInteractions(workflowService);
    }

    @Test
    @DisplayName("LOCAL 流程仍走本地工作流提交")
    void submitLocalWorkflow() {
        BizWorkflow workflow = new BizWorkflow();
        workflow.setId(12L);
        workflow.setEngineType(BizWorkflow.ENGINE_LOCAL);
        when(workflowMapper.selectById(12L)).thenReturn(workflow);
        WorkflowRunVO run = new WorkflowRunVO();
        run.setId(52L);
        when(workflowService.submitRun(eq(12L), any(), eq("SYSTEM"),
                eq("TASK_RUN_PROJECT"), eq(56L))).thenReturn(run);

        Long runId = gateway.submit(12L, Map.of("projectId", 15), "TASK_RUN_PROJECT", 56L);

        assertThat(runId).isEqualTo(52L);
        verify(workflowService).submitRun(12L, Map.of("projectId", 15),
                "SYSTEM", "TASK_RUN_PROJECT", 56L);
        verifyNoInteractions(difyWorkflowService);
    }

    @Test
    @DisplayName("DIFY 流程缺少完整 Key 时返回不可执行原因")
    void checkDifyBinding() {
        BizWorkflow workflow = new BizWorkflow();
        workflow.setId(34L);
        workflow.setName("第五批");
        workflow.setStatus(BizWorkflow.STATUS_ENABLED);
        workflow.setEngineType(BizWorkflow.ENGINE_DIFY);
        when(workflowMapper.selectById(34L)).thenReturn(workflow);
        when(bindingService.resolveCredential(workflow))
                .thenThrow(new RuntimeException("当前流程的 Dify 应用或 API Key 不完整"));

        assertThat(gateway.checkRunnable(34L)).contains("API Key 不完整");
    }
}
