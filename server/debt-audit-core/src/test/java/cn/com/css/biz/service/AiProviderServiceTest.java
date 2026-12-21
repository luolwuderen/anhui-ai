package cn.com.css.biz.service;

import cn.com.css.biz.ai.AiKeyCipher;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.ai.AiProviderResolver;
import cn.com.css.biz.ai.AiProviderSettings;
import cn.com.css.biz.dto.AiProviderSaveRequest;
import cn.com.css.biz.dto.AiProviderVO;
import cn.com.css.biz.entity.SysAiProvider;
import cn.com.css.biz.mapper.SysAiProviderMapper;
import cn.com.css.biz.mapper.SysAiSceneRouteMapper;
import cn.com.css.biz.service.impl.AiProviderServiceImpl;
import cn.com.css.system.mapper.SysParamMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

class AiProviderServiceTest {

    private static final String KEY = "0123456789abcdeffedcba9876543210";
    private static final String IV = "000102030405060708090a0b0c0d0e0f";

    private SysAiProviderMapper providerMapper;
    private SysParamMapper paramMapper;
    private AiProviderResolver resolver;
    private AiProviderService service;
    private AiKeyCipher cipher;

    @BeforeEach
    void setUp() {
        providerMapper = Mockito.mock(SysAiProviderMapper.class);
        paramMapper = Mockito.mock(SysParamMapper.class);
        resolver = Mockito.mock(AiProviderResolver.class);
        cipher = new AiKeyCipher(KEY, IV);
        service = new AiProviderServiceImpl(providerMapper, Mockito.mock(SysAiSceneRouteMapper.class),
                paramMapper, resolver, cipher, Mockito.mock(AiModelGateway.class));
        Mockito.when(providerMapper.selectList(Mockito.any())).thenReturn(List.of(existing()));
    }

    @Test
    @DisplayName("切换全局供应商按参数键定向更新并失效缓存")
    void shouldSwitchActiveByParamKey() {
        Mockito.when(paramMapper.update(Mockito.isNull(), Mockito.any())).thenReturn(1);

        service.switchActive("qwen");

        Mockito.verify(paramMapper).update(Mockito.isNull(), Mockito.any());
        Mockito.verify(resolver).invalidate();
    }

    @Test
    @DisplayName("密钥留空时保持原密文不变，不把空值写入数据库")
    void shouldKeepKeyWhenBlank() {
        AiProviderSaveRequest request = new AiProviderSaveRequest();
        request.setBaseUrl("https://api.deepseek.com/v1");
        request.setMainModel("deepseek-chat");
        Mockito.when(resolver.provider("deepseek")).thenReturn(new AiProviderSettings(
                "deepseek", "DeepSeek", "https://api.deepseek.com/v1", "sk-existing",
                "deepseek-chat", "deepseek-chat", "deepseek-reasoner", true));

        AiProviderVO vo = service.save("deepseek", request);

        ArgumentCaptor<SysAiProvider> captor = ArgumentCaptor.forClass(SysAiProvider.class);
        Mockito.verify(providerMapper).updateById(captor.capture());
        assertThat(captor.getValue().getApiKeyCipher()).isEqualTo(cipher.encrypt("sk-existing"));
        assertThat(vo.isApiKeyConfigured()).isTrue();
    }

    @Test
    @DisplayName("填写新密钥时加密覆盖，接口视图只返回掩码")
    void shouldEncryptNewKeyAndMaskIt() {
        AiProviderSaveRequest request = new AiProviderSaveRequest();
        request.setApiKey("sk-new-key-123456");
        Mockito.when(resolver.provider("deepseek")).thenReturn(new AiProviderSettings(
                "deepseek", "DeepSeek", "https://api.deepseek.com/v1", "sk-new-key-123456",
                "deepseek-chat", "deepseek-chat", "deepseek-reasoner", true));

        AiProviderVO vo = service.save("deepseek", request);

        ArgumentCaptor<SysAiProvider> captor = ArgumentCaptor.forClass(SysAiProvider.class);
        Mockito.verify(providerMapper).updateById(captor.capture());
        assertThat(captor.getValue().getApiKeyCipher()).startsWith("enc:").doesNotContain("sk-new-key");
        assertThat(vo.getApiKeyMasked()).isEqualTo("sk-n********3456");
        assertThat(vo.getApiKeyMasked()).doesNotContain("sk-new-key-123456");
    }

    @Test
    @DisplayName("总览返回两家供应商与七个场景，密钥仅掩码")
    void shouldReturnOverviewWithMaskedKeys() {
        Map<String, AiProviderSettings> providers = new java.util.LinkedHashMap<>();
        providers.put("deepseek", new AiProviderSettings("deepseek", "DeepSeek",
                "https://api.deepseek.com/v1", "sk-deepseek-123456", "deepseek-chat", "deepseek-chat",
                "deepseek-reasoner", true));
        providers.put("qwen", new AiProviderSettings("qwen", "通义千问",
                "https://dashscope.aliyuncs.com/compatible-mode/v1", "", "qwen-turbo", "qwen-plus",
                "qwen-max", true));
        Mockito.when(resolver.snapshot()).thenReturn(new AiProviderResolver.Snapshot(
                providers, "deepseek", Map.of("rule_review", "qwen"), false));

        var overview = service.overview();

        assertThat(overview.getProviders()).hasSize(2);
        assertThat(overview.getScenes()).hasSize(7);
        assertThat(overview.getActive()).isEqualTo("deepseek");
        assertThat(overview.getProviders().get(0).getApiKeyMasked()).contains("********");
        assertThat(overview.getProviders().get(1).isApiKeyConfigured()).isFalse();
    }

    private SysAiProvider existing() {
        SysAiProvider row = new SysAiProvider();
        row.setId(1L);
        row.setProviderCode("deepseek");
        row.setProviderName("DeepSeek");
        row.setBaseUrl("https://api.deepseek.com/v1");
        row.setApiKeyCipher(cipher.encrypt("sk-existing"));
        row.setFastModel("deepseek-chat");
        row.setMainModel("deepseek-chat");
        row.setReviewModel("deepseek-reasoner");
        row.setEnabled(1);
        return row;
    }
}
