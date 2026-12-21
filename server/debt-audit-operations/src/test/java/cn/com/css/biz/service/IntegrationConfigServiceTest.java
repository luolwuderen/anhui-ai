package cn.com.css.biz.service;

import cn.com.css.biz.dto.IntegrationConfigSaveRequest;
import cn.com.css.biz.dto.IntegrationConfigVO;
import cn.com.css.biz.dto.IntegrationTestVO;
import cn.com.css.biz.entity.SysIntegration;
import cn.com.css.biz.integration.IntegratedDebtClient;
import cn.com.css.biz.integration.IntegrationConfig;
import cn.com.css.biz.integration.IntegrationConfigProvider;
import cn.com.css.biz.integration.IntegrationException;
import cn.com.css.biz.integration.IntegrationPage;
import cn.com.css.biz.integration.IntegrationSecretCipher;
import cn.com.css.biz.mapper.SysIntegrationMapper;
import cn.com.css.biz.service.impl.IntegrationConfigServiceImpl;
import cn.com.css.common.exception.BizException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

class IntegrationConfigServiceTest {

    private static final String KEY = "0123456789abcdeffedcba9876543210";
    private static final String IV = "000102030405060708090a0b0c0d0e0f";

    private SysIntegrationMapper mapper;
    private IntegrationConfigProvider provider;
    private IntegratedDebtClient client;
    private IntegrationSecretCipher cipher;
    private IntegrationConfigService service;

    @BeforeEach
    void setUp() {
        mapper = Mockito.mock(SysIntegrationMapper.class);
        provider = Mockito.mock(IntegrationConfigProvider.class);
        client = Mockito.mock(IntegratedDebtClient.class);
        cipher = new IntegrationSecretCipher(KEY, IV);
        service = new IntegrationConfigServiceImpl(mapper, provider, cipher, client);
        Mockito.when(mapper.selectList(Mockito.any())).thenReturn(List.of(existing()));
        Mockito.when(provider.current()).thenReturn(new IntegrationConfig(
                "https://debt.example.com/api", "HMAC", "ak-1", "sk-existing-1234", 10000, 50, true));
    }

    @Test
    @DisplayName("总览只返回密钥掩码与配置状态")
    void shouldMaskSecret() {
        IntegrationConfigVO vo = service.overview();

        assertThat(vo.isAppSecretConfigured()).isTrue();
        assertThat(vo.getAppSecretMasked()).isEqualTo("sk-e********1234");
        assertThat(vo.getAuthType()).isEqualTo("HMAC");
        assertThat(vo.isEnabled()).isTrue();
    }

    @Test
    @DisplayName("保存时密钥留空保持原密文")
    void shouldKeepSecretWhenBlank() {
        IntegrationConfigSaveRequest request = new IntegrationConfigSaveRequest();
        request.setEnabled(true);
        request.setTimeoutMs(8000);

        service.save(request);

        ArgumentCaptor<SysIntegration> captor = ArgumentCaptor.forClass(SysIntegration.class);
        Mockito.verify(mapper).updateById(captor.capture());
        assertThat(captor.getValue().getAppSecretCipher()).isEqualTo(cipher.encrypt("sk-existing-1234"));
        assertThat(captor.getValue().getTimeoutMs()).isEqualTo(8000);
        Mockito.verify(provider).invalidate();
    }

    @Test
    @DisplayName("填写新密钥时加密落库")
    void shouldEncryptNewSecret() {
        IntegrationConfigSaveRequest request = new IntegrationConfigSaveRequest();
        request.setAppSecret("sk-new-secret-5678");

        service.save(request);

        ArgumentCaptor<SysIntegration> captor = ArgumentCaptor.forClass(SysIntegration.class);
        Mockito.verify(mapper).updateById(captor.capture());
        assertThat(captor.getValue().getAppSecretCipher()).startsWith("enc:").doesNotContain("sk-new-secret");
    }

    @Test
    @DisplayName("地址协议非法时拒绝保存")
    void shouldRejectInvalidBaseUrl() {
        IntegrationConfigSaveRequest request = new IntegrationConfigSaveRequest();
        request.setBaseUrl("debt.example.com/api");

        assertThatThrownBy(() -> service.save(request)).isInstanceOf(BizException.class);
    }

    @Test
    @DisplayName("鉴权方式非法时拒绝保存")
    void shouldRejectInvalidAuthType() {
        IntegrationConfigSaveRequest request = new IntegrationConfigSaveRequest();
        request.setAuthType("OAUTH2");

        assertThatThrownBy(() -> service.save(request)).isInstanceOf(BizException.class);
    }

    @Test
    @DisplayName("未配置时连通性测试直接返回提示，不外呼")
    void shouldSkipTestWhenNotConfigured() {
        Mockito.when(provider.current()).thenReturn(new IntegrationConfig("", "HMAC", "", "", 10000, 50, false));

        IntegrationTestVO result = service.test();

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("未启用");
        Mockito.verifyNoInteractions(client);
    }

    @Test
    @DisplayName("连通性测试返回上游待评审数量")
    void shouldReportTestResult() {
        Mockito.when(client.fetchPendingProjects(Mockito.isNull(), Mockito.eq(1), Mockito.eq(1)))
                .thenReturn(new IntegrationPage(List.of(Map.of("projectCode", "P-1")), 3, false, ""));

        IntegrationTestVO result = service.test();

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getMessage()).contains("3");
    }

    @Test
    @DisplayName("连通性测试失败时返回错误码对应提示")
    void shouldReportTestFailure() {
        Mockito.when(client.fetchPendingProjects(Mockito.isNull(), Mockito.eq(1), Mockito.eq(1)))
                .thenThrow(new IntegrationException(IntegrationException.AUTH_FAILED,
                        "上游鉴权失败", false, null, "req-1"));

        IntegrationTestVO result = service.test();

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).isEqualTo("上游鉴权失败");
        assertThat(result.getRequestId()).isEqualTo("req-1");
    }

    private SysIntegration existing() {
        SysIntegration row = new SysIntegration();
        row.setId(1L);
        row.setCode(SysIntegration.CODE_DEBT);
        row.setBaseUrl("https://debt.example.com/api");
        row.setAuthType("HMAC");
        row.setAppKey("ak-1");
        row.setAppSecretCipher(cipher.encrypt("sk-existing-1234"));
        row.setTimeoutMs(10000);
        row.setBatchSize(50);
        row.setEnabled(1);
        row.setRemark("一体化");
        return row;
    }
}
