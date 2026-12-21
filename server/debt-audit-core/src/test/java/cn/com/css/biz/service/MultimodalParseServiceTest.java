package cn.com.css.biz.service;

import cn.com.css.biz.ai.AiConfidenceService;
import cn.com.css.biz.ai.component.SmallModelClient;
import cn.com.css.biz.ai.impl.AiConfidenceServiceImpl;
import cn.com.css.biz.config.AiSimilarityProperties;
import cn.com.css.biz.config.SmallModelProperties;
import cn.com.css.biz.dto.MultimodalRequest;
import cn.com.css.biz.dto.MultimodalVO;
import cn.com.css.biz.service.impl.MultimodalParseServiceImpl;
import cn.com.css.biz.service.impl.TextSimilarityServiceImpl;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.mapper.SysParamMapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

class MultimodalParseServiceTest {

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private MultimodalParseService service(String baseUrl) {
        SmallModelProperties properties = new SmallModelProperties();
        properties.setBaseUrl(baseUrl);
        SmallModelClient client = new SmallModelClient(properties, new ObjectMapper());
        SysParamMapper paramMapper = Mockito.mock(SysParamMapper.class);
        AiConfidenceService confidenceService =
                new AiConfidenceServiceImpl(properties, new AiSimilarityProperties(), paramMapper);
        TextSimilarityService similarity =
                new TextSimilarityServiceImpl(new AiSimilarityProperties(), confidenceService, new ObjectMapper());
        return new MultimodalParseServiceImpl(properties, client, new ObjectMapper(), similarity, confidenceService);
    }

    @Test
    @DisplayName("未部署多模态模型时图表字段转人工")
    void requestsManualWhenModelMissing() {
        MultimodalRequest request = new MultimodalRequest();
        request.setImageUrl("http://example.com/chart.png");

        MultimodalVO result = service("").analyze(request);

        assertThat(result.getMethod()).isEqualTo("MANUAL");
        assertThat(result.isManualRequired()).isTrue();
        assertThat(result.getNotice()).contains("Qwen2.5-VL-3B");
    }

    @Test
    @DisplayName("章面文字与申报单位一致时比对通过")
    void comparesHeaderWithDeclaredUnit() {
        MultimodalRequest request = new MultimodalRequest();
        request.setHeaderText("XX市城市建设投资有限公司");
        request.setDeclaredUnit("XX市城市建设投资有限公司");

        MultimodalVO result = service("").analyze(request);

        assertThat(result.getHeaderMatched()).isTrue();
        assertThat(result.getHeaderScore()).isEqualByComparingTo("1.0000");
    }

    @Test
    @DisplayName("多模态模型返回字段与置信度")
    void extractsFieldsByModel() {
        start("{\"choices\":[{\"message\":{\"content\":\"{\\\"fields\\\":{\\\"总投资\\\":\\\"12000万元\\\"},\\\"confidence\\\":0.9}\"}}]}");
        MultimodalRequest request = new MultimodalRequest();
        request.setImageUrl("http://example.com/chart.png");
        request.setPrompt("总投资");

        MultimodalVO result = service("http://127.0.0.1:" + server.getAddress().getPort() + "/v1").analyze(request);

        assertThat(result.getMethod()).isEqualTo("MODEL");
        assertThat(result.isManualRequired()).isFalse();
        assertThat(result.getConfidence()).isEqualByComparingTo("0.9000");
        assertThat(result.getFields()).containsEntry("总投资", "12000万元");
    }

    @Test
    @DisplayName("既无图片也无章面文字时拒绝解析")
    void rejectsEmptyRequest() {
        assertThatThrownBy(() -> service("").analyze(new MultimodalRequest()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("图片地址或章面文字");
    }

    private void start(String body) {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1/chat/completions", exchange -> {
                exchange.getRequestBody().readAllBytes();
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            });
            server.start();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
