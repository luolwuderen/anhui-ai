package cn.com.css.biz.service;

import cn.com.css.biz.ai.AiKeyCipher;
import cn.com.css.biz.ai.AiServiceProbe;
import cn.com.css.biz.config.AiSimilarityProperties;
import cn.com.css.biz.config.DocumentParseProperties;
import cn.com.css.biz.config.MilvusProperties;
import cn.com.css.biz.config.SmallModelProperties;
import cn.com.css.biz.dto.AiServiceSaveRequest;
import cn.com.css.biz.dto.AiServiceTestVO;
import cn.com.css.biz.dto.AiServiceVO;
import cn.com.css.biz.entity.SysAiService;
import cn.com.css.biz.mapper.SysAiServiceMapper;
import cn.com.css.biz.service.impl.AiServiceConfigServiceImpl;
import cn.com.css.common.exception.BizException;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AiServiceConfigServiceTest {

    @Mock
    private SysAiServiceMapper serviceMapper;
    @Mock
    private AiKeyCipher keyCipher;
    @Mock
    private AiServiceProbe probe;

    private DocumentParseProperties parseProperties;
    private SmallModelProperties smallModelProperties;
    private AiSimilarityProperties similarityProperties;
    private MilvusProperties milvusProperties;
    private AiServiceConfigService service;
    private final Map<String, SysAiService> store = new LinkedHashMap<>();

    @BeforeEach
    void setUp() {
        parseProperties = new DocumentParseProperties();
        smallModelProperties = new SmallModelProperties();
        similarityProperties = new AiSimilarityProperties();
        milvusProperties = new MilvusProperties();
        service = new AiServiceConfigServiceImpl(serviceMapper, keyCipher, new ObjectMapper(), probe,
                parseProperties, smallModelProperties, similarityProperties, milvusProperties);
        store.clear();
        when(serviceMapper.selectList(any())).thenAnswer(inv -> new ArrayList<>(store.values()));
        doAnswer(inv -> {
            SysAiService row = inv.getArgument(0);
            store.put(row.getServiceCode(), row);
            return 1;
        }).when(serviceMapper).insert(any(SysAiService.class));
        doAnswer(inv -> {
            SysAiService row = inv.getArgument(0);
            store.put(row.getServiceCode(), row);
            return 1;
        }).when(serviceMapper).updateById(any(SysAiService.class));
        when(keyCipher.encrypt(anyString())).thenReturn("ENC");
        when(keyCipher.decrypt(anyString())).thenAnswer(inv -> {
            String value = inv.getArgument(0);
            return "ENC".equals(value) ? "old-key" : value;
        });
        when(keyCipher.mask(anyString())).thenReturn("MASK");
    }

    @Test
    @DisplayName("保存配置时地址去空格、密钥加密落库并即时应用到运行参数")
    void shouldSaveAndApplyImmediately() {
        AiServiceSaveRequest request = new AiServiceSaveRequest();
        request.setBaseUrl("  http://192.168.1.20:9001  ");
        request.setApiKey("sk-parse");
        request.setModel("layout-v2");

        AiServiceVO vo = service.save("parse", request);

        verify(keyCipher).encrypt("sk-parse");
        assertThat(store.get("parse").getApiKeyCipher()).isEqualTo("ENC");
        assertThat(parseProperties.getBaseUrl()).isEqualTo("http://192.168.1.20:9001");
        assertThat(parseProperties.getApiKey()).isEqualTo("old-key");
        assertThat(parseProperties.getModel()).isEqualTo("layout-v2");
        assertThat(vo.isApiKeyConfigured()).isTrue();
        assertThat(vo.getApiKeyMasked()).isEqualTo("MASK");
        assertThat(vo.isUsable()).isTrue();
    }

    @Test
    @DisplayName("密钥留空时保持原密钥，不覆盖密文")
    void shouldKeepExistingKeyWhenBlank() {
        store.put("similarity", row("similarity", "http://host:8001/v1", "ENC",
                "{\"model\":\"bge-small-zh\",\"threshold\":0.82}"));

        AiServiceSaveRequest request = new AiServiceSaveRequest();
        request.setBaseUrl("http://host:8002/v1");
        service.save("similarity", request);

        verify(keyCipher, never()).encrypt(anyString());
        assertThat(store.get("similarity").getApiKeyCipher()).isEqualTo("ENC");
        assertThat(similarityProperties.getBaseUrl()).isEqualTo("http://host:8002/v1");
        assertThat(similarityProperties.getModel()).isEqualTo("bge-small-zh");
    }

    @Test
    @DisplayName("不支持的服务编码与越界阈值均被拒绝")
    void shouldRejectIllegalInput() {
        assertThatThrownBy(() -> service.save("unknown", new AiServiceSaveRequest()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不支持的 AI 服务");

        AiServiceSaveRequest request = new AiServiceSaveRequest();
        request.setThreshold(1.5);
        assertThatThrownBy(() -> service.save("similarity", request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("相似度阈值");
    }

    @Test
    @DisplayName("未配置地址时连通性测试直接返回失败且不发起外部调用")
    void shouldFailTestWithoutBaseUrl() {
        AiServiceTestVO result = service.test("small-model");

        assertThat(result.success()).isFalse();
        assertThat(result.message()).contains("未配置接入地址");
        verify(probe, never()).probeSmallModel(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("已配置地址时按服务契约探测并透传结果")
    void shouldProbeConfiguredService() {
        store.put("similarity", row("similarity", "http://host:8001/v1", "",
                "{\"model\":\"bge-small-zh\",\"threshold\":0.9}"));
        when(probe.probeSimilarity("http://host:8001/v1", "", "bge-small-zh"))
                .thenReturn(new AiServiceProbe.Result(true, 12L, "连通正常"));

        AiServiceTestVO result = service.test("similarity");

        assertThat(result.success()).isTrue();
        assertThat(result.model()).isEqualTo("bge-small-zh");
        assertThat(result.latencyMs()).isEqualTo(12L);
        assertThat(result.message()).isEqualTo("连通正常");
    }

    @Test
    @DisplayName("总览按四类服务返回，未配置的服务明确可用状态")
    void shouldListThreeServices() {
        store.put("parse", row("parse", "http://host:9001", "ENC", "{\"model\":\"\"}"));

        List<AiServiceVO> list = service.overview();

        assertThat(list).hasSize(4);
        AiServiceVO parse = list.stream().filter(item -> "parse".equals(item.getCode())).findFirst().orElseThrow();
        AiServiceVO small = list.stream().filter(item -> "small-model".equals(item.getCode())).findFirst().orElseThrow();
        assertThat(parse.isUsable()).isTrue();
        assertThat(parse.getApiKeyMasked()).isEqualTo("MASK");
        assertThat(small.isUsable()).isFalse();
        assertThat(small.getClassifyModel()).isEqualTo("ERNIE-3.0-Tiny");
        assertThat(small.isEnabled()).isTrue();
    }

    @Test
    @DisplayName("向量检索库保存集合名与维度后即时回写到运行参数")
    void shouldSaveMilvusSettings() {
        AiServiceSaveRequest request = new AiServiceSaveRequest();
        request.setBaseUrl("http://192.168.1.30:19530");
        request.setCollection("kb_index");
        request.setDimension(512);

        AiServiceVO vo = service.save("milvus", request);

        assertThat(milvusProperties.getBaseUrl()).isEqualTo("http://192.168.1.30:19530");
        assertThat(milvusProperties.getCollection()).isEqualTo("kb_index");
        assertThat(milvusProperties.getDimension()).isEqualTo(512);
        assertThat(vo.getCollection()).isEqualTo("kb_index");
        assertThat(vo.getDimension()).isEqualTo(512);
        assertThat(vo.isUsable()).isTrue();

        when(probe.probeMilvus("http://192.168.1.30:19530", ""))
                .thenReturn(new AiServiceProbe.Result(true, 8L, "连通正常"));
        assertThat(service.test("milvus").success()).isTrue();
        assertThat(service.test("milvus").model()).isEqualTo("kb_index");
    }

    private SysAiService row(String code, String baseUrl, String cipher, String configJson) {
        SysAiService row = new SysAiService();
        row.setServiceCode(code);
        row.setServiceName(code);
        row.setBaseUrl(baseUrl);
        row.setApiKeyCipher(cipher);
        row.setConfigJson(configJson);
        row.setEnabled(1);
        return row;
    }
}
