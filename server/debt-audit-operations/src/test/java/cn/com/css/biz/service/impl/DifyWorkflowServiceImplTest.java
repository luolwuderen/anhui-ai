package cn.com.css.biz.service.impl;

import cn.com.css.biz.dify.DifyClientException;
import cn.com.css.biz.dify.DifyConfig;
import cn.com.css.biz.dify.DifyConfigProvider;
import cn.com.css.biz.dify.DifyWorkflowClient;
import cn.com.css.biz.dto.DifyConnectivityVO;
import cn.com.css.biz.dto.DifyRunRequest;
import cn.com.css.biz.dto.DifyRunVO;
import cn.com.css.biz.entity.BizWorkflowDifyRun;
import cn.com.css.biz.mapper.BizWorkflowDifyRunMapper;
import cn.com.css.biz.service.WorkflowDifyBindingService;
import cn.com.css.common.exception.BizException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

class DifyWorkflowServiceImplTest {

    private DifyConfigProvider configProvider;
    private DifyWorkflowClient client;
    private BizWorkflowDifyRunMapper runMapper;
    private WorkflowDifyBindingService bindingService;
    private ApplicationEventPublisher eventPublisher;
    private Executor executor;
    private DifyWorkflowServiceImpl service;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AtomicReference<String> insertedStatus = new AtomicReference<>();
    private final AtomicReference<Long> insertedWorkflowId = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        configProvider = Mockito.mock(DifyConfigProvider.class);
        client = Mockito.mock(DifyWorkflowClient.class);
        runMapper = Mockito.mock(BizWorkflowDifyRunMapper.class);
        bindingService = Mockito.mock(WorkflowDifyBindingService.class);
        eventPublisher = Mockito.mock(ApplicationEventPublisher.class);
        executor = Runnable::run;
        Mockito.when(bindingService.findDifyCredential(any())).thenReturn(null);
        service = new DifyWorkflowServiceImpl(configProvider, client, runMapper, objectMapper,
                bindingService, eventPublisher, executor);
        Mockito.when(runMapper.insert(any(BizWorkflowDifyRun.class))).thenAnswer(invocation -> {
            BizWorkflowDifyRun row = invocation.getArgument(0);
            row.setId(9L);
            insertedStatus.set(row.getStatus());
            insertedWorkflowId.set(row.getWorkflowId());
            return 1;
        });
    }

    private DifyConfig configured() {
        return new DifyConfig(true, "http://dify.local", "http://dify.local/v1", "app-1", "app-key", "debt-audit", 60,
                false, "", false, "");
    }

    @Test
    @DisplayName("试运行成功：先落 RUNNING，再按 Dify 响应更新为 SUCCEEDED 并保存节点结果")
    void shouldPersistRunResult() throws Exception {
        Mockito.when(configProvider.current()).thenReturn(configured());
        Mockito.when(client.runWorkflow(any(), any())).thenReturn(objectMapper.readTree("""
                {"task_id":"t-1","workflow_run_id":"r-1","data":{"status":"succeeded",
                 "outputs":{"summary":"通过"},"error":null,"total_tokens":33,"total_steps":2,
                 "steps":[{"index":1,"title":"开始","status":"succeeded"}]}}
                """));

        DifyRunRequest request = new DifyRunRequest();
        request.setWorkflowId(21L);
        request.setInputs(Map.of("projectCode", "P-1"));

        DifyRunVO vo = service.run(request);

        assertThat(insertedStatus.get()).isEqualTo("RUNNING");
        assertThat(insertedWorkflowId.get()).isEqualTo(21L);

        ArgumentCaptor<BizWorkflowDifyRun> updated = ArgumentCaptor.forClass(BizWorkflowDifyRun.class);
        verify(runMapper).updateById(updated.capture());
        assertThat(updated.getValue().getStatus()).isEqualTo("SUCCEEDED");
        assertThat(updated.getValue().getDifyRunId()).isEqualTo("r-1");
        assertThat(updated.getValue().getTotalTokens()).isEqualTo(33L);
        assertThat(updated.getValue().getElapsedMs()).isNotNull();

        assertThat(vo.getStatus()).isEqualTo("SUCCEEDED");
        assertThat(vo.getOutputs()).containsEntry("summary", "通过");
        assertThat(vo.getSteps()).hasSize(1);
    }

    @Test
    @DisplayName("任务桥接异步提交：关联字段落库、补 project_id 入参并发布终态事件")
    @SuppressWarnings("unchecked")
    void shouldSubmitTaskRunAndPublishFinishedEvent() throws Exception {
        Mockito.when(configProvider.current()).thenReturn(configured());
        Mockito.when(client.runWorkflow(any(), any())).thenReturn(objectMapper.readTree("""
                {"task_id":"t-2","workflow_run_id":"r-2","data":{"status":"succeeded",
                 "outputs":{"conclusion":"FAIL","items_json":"[]"},"total_steps":9}}
                """));

        Long difyRunId = service.submitTaskRun(34L,
                Map.of("projectId", 15, "taskRunId", 31),
                "TASK_RUN_PROJECT", 83L);

        assertThat(difyRunId).isEqualTo(9L);
        ArgumentCaptor<BizWorkflowDifyRun> rowCaptor = ArgumentCaptor.forClass(BizWorkflowDifyRun.class);
        verify(runMapper).insert(rowCaptor.capture());
        assertThat(rowCaptor.getValue().getBizType()).isEqualTo("TASK_RUN_PROJECT");
        assertThat(rowCaptor.getValue().getBizId()).isEqualTo(83L);

        ArgumentCaptor<Map<String, Object>> inputsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(client).runWorkflow(any(), inputsCaptor.capture());
        assertThat(inputsCaptor.getValue()).containsEntry("project_id", "15");

        ArgumentCaptor<cn.com.css.biz.workflow.trigger.WorkflowRunFinishedEvent> eventCaptor =
                ArgumentCaptor.forClass(cn.com.css.biz.workflow.trigger.WorkflowRunFinishedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        var event = eventCaptor.getValue();
        assertThat(event.bizType()).isEqualTo("TASK_RUN_PROJECT");
        assertThat(event.bizId()).isEqualTo(83L);
        assertThat(event.status()).isEqualTo("SUCCESS");
        assertThat(event.output()).containsEntry("conclusion", "FAIL");
    }

    @Test
    @DisplayName("试运行失败：运行记录落 FAILED 并抛出业务异常，不伪造成功")
    void shouldMarkFailedWhenDifyRejects() {
        Mockito.when(configProvider.current()).thenReturn(configured());
        Mockito.when(client.runWorkflow(any(), any()))
                .thenThrow(new DifyClientException("Dify 拒绝访问（401），请检查应用密钥是否有效：unauthorized", 401, null));

        DifyRunRequest request = new DifyRunRequest();
        request.setInputs(Map.of());

        assertThatThrownBy(() -> service.run(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("401");

        ArgumentCaptor<BizWorkflowDifyRun> updated = ArgumentCaptor.forClass(BizWorkflowDifyRun.class);
        verify(runMapper).updateById(updated.capture());
        assertThat(updated.getValue().getStatus()).isEqualTo("FAILED");
        assertThat(updated.getValue().getErrorMessage()).contains("401");
    }

    @Test
    @DisplayName("未配置时直接提示补参数，不发起调用")
    void shouldRejectWhenNotConfigured() {
        Mockito.when(configProvider.current()).thenReturn(new DifyConfig(true, "", "", "", "", "debt-audit", 60,
                false, "", false, ""));

        assertThatThrownBy(() -> service.run(new DifyRunRequest()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("dify.api.base-url");
        Mockito.verifyNoInteractions(client);
    }

    @Test
    @DisplayName("连通性探测：未配置给出明确缺口，不抛异常")
    void shouldReportNotConfigured() {
        Mockito.when(configProvider.current()).thenReturn(new DifyConfig(false, "", "", "", "", "debt-audit", 60,
                false, "", false, ""));

        DifyConnectivityVO vo = service.connectivity();

        assertThat(vo.isOk()).isFalse();
        assertThat(vo.getMessage()).contains("未配置 Dify");
    }

    @Test
    @DisplayName("配置视图：密钥只回传是否已配置，并给出降级提示")
    void shouldMaskApiKeyInConfig() {
        Mockito.when(configProvider.current()).thenReturn(configured());

        var vo = service.config();

        assertThat(vo.isReady()).isTrue();
        assertThat(vo.isApiKeyConfigured()).isTrue();
        assertThat(vo.getEmbedUrl()).isEqualTo("http://dify.local/app/app-1/workflow");
        assertThat(vo.getNotice()).isEmpty();
    }
}
