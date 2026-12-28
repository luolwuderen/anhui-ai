package cn.com.css.biz.service;

import cn.com.css.biz.dify.DifyAppProvisionClient;
import cn.com.css.biz.dify.DifyConfig;
import cn.com.css.biz.dify.DifyConfigProvider;
import cn.com.css.biz.dto.WorkflowDifyBindRequest;
import cn.com.css.biz.dto.WorkflowDifyBindingVO;
import cn.com.css.biz.entity.BizWorkflow;
import cn.com.css.biz.integration.IntegrationSecretCipher;
import cn.com.css.biz.mapper.BizWorkflowMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WorkflowDifyBindingServiceTest {

    private BizWorkflowMapper workflowMapper;
    private DifyAppProvisionClient provisionClient;
    private IntegrationSecretCipher cipher;
    private DifyConfigProvider configProvider;
    private WorkflowDifyBindingService service;

    @BeforeEach
    void setUp() {
        workflowMapper = mock(BizWorkflowMapper.class);
        provisionClient = mock(DifyAppProvisionClient.class);
        cipher = mock(IntegrationSecretCipher.class);
        configProvider = mock(DifyConfigProvider.class);
        service = new WorkflowDifyBindingService(workflowMapper, provisionClient, cipher, configProvider);

        when(cipher.encrypt(anyString())).thenReturn("enc:cipher");
        when(cipher.decrypt(anyString())).thenReturn("app-decrypted-key");
        when(configProvider.current()).thenReturn(new DifyConfig(
                true, "http://dify.local", "http://dify.local/v1", "global-app", "global-key",
                "audit", 60, true, "http://dify.local", false, "tool-token", ""));
    }

    private BizWorkflow workflow() {
        BizWorkflow workflow = new BizWorkflow();
        workflow.setId(27L);
        workflow.setName("临时流程");
        workflow.setDescription("描述");
        workflow.setEngineType(BizWorkflow.ENGINE_LOCAL);
        return workflow;
    }

    @Test
    @DisplayName("手动绑定已有 Dify 应用：加密 Key、切换引擎并生成独立嵌入地址")
    void bindExistingApp() {
        BizWorkflow workflow = workflow();
        when(workflowMapper.selectById(27L)).thenReturn(workflow);
        when(workflowMapper.selectCount(any())).thenReturn(0L);

        WorkflowDifyBindRequest request = new WorkflowDifyBindRequest();
        request.setAppId("app-x");
        request.setApiKey("app-plain-key");

        WorkflowDifyBindingVO vo = service.bind(27L, request);

        ArgumentCaptor<BizWorkflow> captor = ArgumentCaptor.forClass(BizWorkflow.class);
        verify(workflowMapper).updateById(captor.capture());
        BizWorkflow saved = captor.getValue();
        assertThat(saved.getEngineType()).isEqualTo("DIFY");
        assertThat(saved.getDifyAppId()).isEqualTo("app-x");
        assertThat(saved.getDifyApiKeyCipher()).isEqualTo("enc:cipher");
        assertThat(saved.getDifyBoundTime()).isNotNull();

        verify(provisionClient, never()).createWorkflowApp(anyString(), anyString());
        verify(provisionClient, never()).createAppApiKey(anyString());
        assertThat(vo.getAppId()).isEqualTo("app-x");
        assertThat(vo.getEmbedUrl()).isEqualTo("/dify/app/app-x/workflow");
        assertThat(vo.getReady()).isTrue();
    }

    @Test
    @DisplayName("未传应用信息时自动创建 Dify 应用和 API Key")
    void autoProvisionApp() {
        BizWorkflow workflow = workflow();
        when(workflowMapper.selectById(27L)).thenReturn(workflow);
        when(provisionClient.createWorkflowApp(anyString(), anyString()))
                .thenReturn(new DifyAppProvisionClient.CreatedApp("app-new", "临时流程 (#27)"));
        when(provisionClient.createAppApiKey("app-new")).thenReturn("app-generated-key");

        WorkflowDifyBindingVO vo = service.bind(27L, null);

        verify(provisionClient).createWorkflowApp("临时流程 (#27)", "描述");
        verify(provisionClient).createAppApiKey("app-new");
        verify(cipher).encrypt("app-generated-key");
        assertThat(vo.getAppId()).isEqualTo("app-new");
        assertThat(vo.getEngineType()).isEqualTo("DIFY");
    }

    @Test
    @DisplayName("LOCAL 流程解析 Dify 凭证返回 null，兼容全局 Dify 应用")
    void localWorkflowReturnsNoCredential() {
        BizWorkflow workflow = workflow();
        when(workflowMapper.selectById(21L)).thenReturn(workflow);

        assertThat(service.findDifyCredential(21L)).isNull();
    }
}
