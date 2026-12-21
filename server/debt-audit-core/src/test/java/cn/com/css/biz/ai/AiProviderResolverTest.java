package cn.com.css.biz.ai;

import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.impl.AiProviderResolverImpl;
import cn.com.css.biz.config.AiModelProperties;
import cn.com.css.biz.entity.SysAiProvider;
import cn.com.css.biz.entity.SysAiSceneRoute;
import cn.com.css.biz.mapper.SysAiProviderMapper;
import cn.com.css.biz.mapper.SysAiSceneRouteMapper;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

class AiProviderResolverTest {

    private static final String KEY = "0123456789abcdeffedcba9876543210";
    private static final String IV = "000102030405060708090a0b0c0d0e0f";

    private SysAiProviderMapper providerMapper;
    private SysAiSceneRouteMapper routeMapper;
    private SysParamMapper paramMapper;
    private AiModelProperties properties;
    private AiKeyCipher cipher;
    private AiProviderResolver resolver;

    @BeforeEach
    void setUp() {
        providerMapper = Mockito.mock(SysAiProviderMapper.class);
        routeMapper = Mockito.mock(SysAiSceneRouteMapper.class);
        paramMapper = Mockito.mock(SysParamMapper.class);
        properties = new AiModelProperties();
        cipher = new AiKeyCipher(KEY, IV);
        resolver = new AiProviderResolverImpl(providerMapper, routeMapper, paramMapper, properties, cipher);
        Mockito.when(paramMapper.selectParams(Mockito.anyList())).thenReturn(List.of(active("deepseek")));
        Mockito.when(routeMapper.selectList(Mockito.any())).thenReturn(List.of());
    }

    @Test
    @DisplayName("默认供应商可用时优先其快通道模型，未配置密钥的供应商不进入候选")
    void shouldResolveActiveProvider() {
        Mockito.when(providerMapper.selectList(Mockito.any())).thenReturn(List.of(
                row("deepseek", "https://api.deepseek.com/v1", "sk-deepseek", "deepseek-chat", "deepseek-chat", "deepseek-reasoner"),
                row("qwen", "https://dashscope.aliyuncs.com/compatible-mode/v1", "", "qwen-turbo", "qwen-plus", "qwen-max")));

        List<AiModelCandidate> candidates = resolver.candidates(AiChatScene.FRAGMENT);

        assertThat(candidates).isNotEmpty();
        assertThat(candidates.get(0).provider()).isEqualTo("deepseek");
        assertThat(candidates.get(0).model()).isEqualTo("deepseek-chat");
        assertThat(candidates).noneMatch(item -> item.provider().equals("qwen"));
        assertThat(resolver.available()).isTrue();
        assertThat(resolver.activeCode()).isEqualTo("deepseek");
    }

    @Test
    @DisplayName("场景覆盖优先于全局默认")
    void shouldPreferSceneRoute() {
        Mockito.when(providerMapper.selectList(Mockito.any())).thenReturn(List.of(
                row("deepseek", "https://api.deepseek.com/v1", "sk-deepseek", "deepseek-chat", "deepseek-chat", "deepseek-reasoner"),
                row("qwen", "https://dashscope.aliyuncs.com/compatible-mode/v1", "sk-qwen", "qwen-turbo", "qwen-plus", "qwen-max")));
        SysAiSceneRoute route = new SysAiSceneRoute();
        route.setScene("rule_review");
        route.setProviderCode("qwen");
        Mockito.when(routeMapper.selectList(Mockito.any())).thenReturn(List.of(route));
        resolver.invalidate();

        List<AiModelCandidate> candidates = resolver.candidates(AiChatScene.RULE_REVIEW);

        assertThat(candidates.get(0).provider()).isEqualTo("qwen");
        assertThat(candidates.get(0).model()).isEqualTo("qwen-max");
    }

    @Test
    @DisplayName("两家都未配置时回落旧单通道，跨供应商兜底保留对方候选")
    void shouldFallbackToLegacyChannel() {
        Mockito.when(providerMapper.selectList(Mockito.any())).thenReturn(List.of());
        properties.setBaseUrl("https://legacy.example.com/v1");
        properties.setApiKey("sk-legacy");
        properties.setFastModel("legacy-fast");
        properties.setMainModel("legacy-main");
        resolver.invalidate();

        List<AiModelCandidate> candidates = resolver.candidates(AiChatScene.FRAGMENT);

        assertThat(candidates).extracting(AiModelCandidate::provider).containsOnly("default");
        assertThat(candidates.get(0).model()).isEqualTo("legacy-fast");
        assertThat(resolver.available()).isTrue();
    }

    @Test
    @DisplayName("首选供应商不可用时自动切到另一家")
    void shouldSwitchToOtherUsableProvider() {
        Mockito.when(providerMapper.selectList(Mockito.any())).thenReturn(List.of(
                row("deepseek", "https://api.deepseek.com/v1", "", "deepseek-chat", "deepseek-chat", "deepseek-reasoner"),
                row("qwen", "https://dashscope.aliyuncs.com/compatible-mode/v1", "sk-qwen", "qwen-turbo", "qwen-plus", "qwen-max")));

        List<AiModelCandidate> candidates = resolver.candidates(AiChatScene.QA);

        assertThat(candidates.get(0).provider()).isEqualTo("qwen");
    }

    @Test
    @DisplayName("停用的供应商不参与候选")
    void shouldSkipDisabledProvider() {
        SysAiProvider row = row("deepseek", "https://api.deepseek.com/v1", "sk-deepseek",
                "deepseek-chat", "deepseek-chat", "deepseek-reasoner");
        row.setEnabled(0);
        Mockito.when(providerMapper.selectList(Mockito.any())).thenReturn(List.of(row));

        assertThat(resolver.candidates(AiChatScene.FRAGMENT)).isEmpty();
        assertThat(resolver.available()).isFalse();
    }

    private SysAiProvider row(String code, String baseUrl, String apiKey, String fast, String main, String review) {
        SysAiProvider row = new SysAiProvider();
        row.setProviderCode(code);
        row.setProviderName(code);
        row.setBaseUrl(baseUrl);
        row.setApiKeyCipher(apiKey == null || apiKey.isBlank() ? "" : cipher.encrypt(apiKey));
        row.setFastModel(fast);
        row.setMainModel(main);
        row.setReviewModel(review);
        row.setEnabled(1);
        return row;
    }

    private SysParam active(String value) {
        SysParam param = new SysParam();
        param.setParamKey(AiProviderResolver.ACTIVE_KEY);
        param.setParamValue(value);
        return param;
    }
}
