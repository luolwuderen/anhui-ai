package cn.com.css.biz.workflow.node;

import cn.com.css.biz.dify.DifyConfig;
import cn.com.css.biz.dify.DifyConfigProvider;
import cn.com.css.biz.dto.DifyRunRequest;
import cn.com.css.biz.dto.DifyRunVO;
import cn.com.css.biz.service.DifyWorkflowService;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.common.exception.BizException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Dify 节点单测：未配置降级、输入模板占位符替换、固定字段透传与失败口径。
 */
@ExtendWith(MockitoExtension.class)
class DifyWorkflowNodeHandlerTest {

    @Mock
    private DifyWorkflowService difyWorkflowService;

    @Mock
    private DifyConfigProvider configProvider;

    private DifyWorkflowNodeHandler handler;

    @BeforeEach
    void setUp() {
        handler = new DifyWorkflowNodeHandler(difyWorkflowService, configProvider, new ObjectMapper());
    }

    @Test
    @DisplayName("声明节点类型、产出键与 SKIP 默认策略")
    void shouldDeclareMetadata() {
        assertThat(handler.types()).containsExactly(WorkflowNodeTypes.DIFY);
        assertThat(handler.produces()).contains("difyOutput", "difyRunId");
        assertThat(handler.defaultPolicy()).isEqualTo(WorkflowNodePolicies.SKIP);
        assertThat(WorkflowNodeTypes.ALL).contains(WorkflowNodeTypes.DIFY);
    }

    @Test
    @DisplayName("未启用或未配置时降级输出，不发起调用")
    void shouldDegradeWhenNotConfigured() {
        when(configProvider.current()).thenReturn(new DifyConfig(false, "", "", "", "", "u", 120,
                false, "", false, ""));
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("projectId", 7L);

        Map<String, Object> output = handler.handle(node(Map.of()), input, Map.of());

        assertThat(output).containsEntry("degraded", true);
        assertThat(output).containsEntry("difyStatus", "UNCONFIGURED");
        assertThat(output.get("message").toString()).contains("未配置 Dify");
        assertThat(output).containsEntry("projectId", 7L);
        verify(difyWorkflowService, never()).run(any());
    }

    @Test
    @DisplayName("输入模板按 {{key}} 替换上游入参")
    void shouldResolvePlaceholdersInTemplate() {
        when(configProvider.current()).thenReturn(configured());
        when(difyWorkflowService.run(any())).thenReturn(succeeded());
        Map<String, Object> config = Map.of(
                "inputs", "{\"projectId\":\"{{projectId}}\",\"query\":\"{{ query }}\",\"fixed\":\"v1\"}");
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("projectId", 7L);
        input.put("query", "资本金比例");

        Map<String, Object> output = handler.handle(node(config), input, Map.of());

        ArgumentCaptor<DifyRunRequest> captor = ArgumentCaptor.forClass(DifyRunRequest.class);
        verify(difyWorkflowService).run(captor.capture());
        assertThat(captor.getValue().getInputs())
                .containsEntry("projectId", "7")
                .containsEntry("query", "资本金比例")
                .containsEntry("fixed", "v1");
        assertThat(output).containsEntry("difyOutput", Map.of("conclusion", "通过"));
        assertThat(output).containsEntry("difyRunId", "dify-run-1");
    }

    @Test
    @DisplayName("未配置模板时按固定字段透传，长正文截断到 4000 字")
    void shouldPassThroughBusinessFields() {
        when(configProvider.current()).thenReturn(configured());
        when(difyWorkflowService.run(any())).thenReturn(succeeded());
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("projectId", 7L);
        input.put("projectName", "示例项目");
        input.put("noise", "不该透传");
        input.put("text", "字".repeat(5_000));

        handler.handle(node(Map.of()), input, Map.of());

        ArgumentCaptor<DifyRunRequest> captor = ArgumentCaptor.forClass(DifyRunRequest.class);
        verify(difyWorkflowService).run(captor.capture());
        Map<String, Object> inputs = captor.getValue().getInputs();
        assertThat(inputs).containsEntry("projectId", 7L).containsEntry("projectName", "示例项目");
        assertThat(inputs).doesNotContainKey("noise");
        assertThat(inputs.get("text").toString()).hasSize(4_000);
    }

    @Test
    @DisplayName("Dify 运行未成功时抛出业务异常，交由节点失败策略处理")
    void shouldFailWhenRunNotSucceeded() {
        when(configProvider.current()).thenReturn(configured());
        DifyRunVO failed = new DifyRunVO();
        failed.setRunNo("DF001");
        failed.setStatus("FAILED");
        failed.setErrorMessage("上游节点超时");
        when(difyWorkflowService.run(any())).thenReturn(failed);

        assertThatThrownBy(() -> handler.handle(node(Map.of()), Map.of(), Map.of()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("上游节点超时");
    }

    @Test
    @DisplayName("输入模板不是合法 JSON 时给出明确错误")
    void shouldRejectInvalidTemplate() {
        when(configProvider.current()).thenReturn(configured());

        assertThatThrownBy(() -> handler.handle(node(Map.of("inputs", "not-json")), Map.of(), Map.of()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("输入模板不是合法 JSON");
    }

    private static WorkflowNode node(Map<String, Object> config) {
        WorkflowNode node = new WorkflowNode();
        node.setId("n1");
        node.setType(WorkflowNodeTypes.DIFY);
        node.setName("Dify 研判");
        node.setConfig(new LinkedHashMap<>(config));
        return node;
    }

    private static DifyConfig configured() {
        return new DifyConfig(true, "http://dify.local", "http://dify.local/v1", "app-1", "k",
                "debt-audit", 120, false, "", false, "");
    }

    private static DifyRunVO succeeded() {
        DifyRunVO run = new DifyRunVO();
        run.setRunNo("DF001");
        run.setDifyRunId("dify-run-1");
        run.setStatus("SUCCEEDED");
        run.setElapsedMs(1200L);
        run.setOutputs(Map.of("conclusion", "通过"));
        return run;
    }
}
