package cn.com.css.biz.service;

import cn.com.css.biz.ai.AiConfidenceService;
import cn.com.css.biz.ai.impl.AiConfidenceServiceImpl;
import cn.com.css.biz.config.AiSimilarityProperties;
import cn.com.css.biz.config.SmallModelProperties;
import cn.com.css.biz.dto.TextSimilarityRequest;
import cn.com.css.biz.dto.TextSimilarityVO;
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

class TextSimilarityServiceTest {

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private TextSimilarityService service(String baseUrl) {
        AiSimilarityProperties properties = new AiSimilarityProperties();
        properties.setBaseUrl(baseUrl);
        properties.setThreshold(0.82);
        properties.setTimeoutMs(3000);
        SysParamMapper paramMapper = Mockito.mock(SysParamMapper.class);
        AiConfidenceService confidenceService =
                new AiConfidenceServiceImpl(new SmallModelProperties(), properties, paramMapper);
        return new TextSimilarityServiceImpl(properties, confidenceService, new ObjectMapper());
    }

    private TextSimilarityRequest request(String left, String right) {
        TextSimilarityRequest request = new TextSimilarityRequest();
        request.setLeftText(left);
        request.setRightText(right);
        return request;
    }

    @Test
    @DisplayName("未接入语义服务时按编辑距离比对，完全一致得 1 分")
    void fallsBackToEditDistance() {
        TextSimilarityVO result = service("").compare(
                request("城东产业园区基础设施建设项目", "城东产业园区基础设施建设项目"));

        assertThat(result.getMethod()).isEqualTo("EDIT");
        assertThat(result.isMatched()).isTrue();
        assertThat(result.getScore()).isEqualByComparingTo("1.0000");
        assertThat(result.getNotice()).contains("编辑距离");
        assertThat(result.getLeftLength()).isEqualTo(14);
    }

    @Test
    @DisplayName("文本差异较大且阈值抬高后判定不一致")
    void rejectsWhenBelowThreshold() {
        TextSimilarityRequest request = request("项目总投资 12000 万元", "项目总投资 9800 万元");
        request.setThreshold(0.99);
        TextSimilarityVO result = service("").compare(request);

        assertThat(result.isMatched()).isFalse();
        assertThat(result.getScore()).isLessThan(result.getThreshold());
        assertThat(result.getThreshold()).isEqualByComparingTo("0.9900");
    }

    @Test
    @DisplayName("接入语义服务后按余弦相似度判定并标注 SEMANTIC")
    void usesSemanticEmbedding() {
        start(200, "{\"data\":[{\"embedding\":[1.0,0.0]},{\"embedding\":[0.9,0.1]}]}");

        TextSimilarityVO result = service("http://127.0.0.1:" + server.getAddress().getPort() + "/v1")
                .compare(request("项目资本金比例", "项目资本金占比"));

        assertThat(result.getMethod()).isEqualTo("SEMANTIC");
        assertThat(result.isDegraded()).isFalse();
        assertThat(result.getSemanticScore()).isEqualByComparingTo("0.9939");
        assertThat(result.getScore()).isEqualByComparingTo("0.9939");
        assertThat(result.isMatched()).isTrue();
    }

    @Test
    @DisplayName("语义服务异常时回落编辑距离并标记 degraded")
    void degradesWhenSemanticFails() {
        start(500, "{\"error\":\"unavailable\"}");

        TextSimilarityVO result = service("http://127.0.0.1:" + server.getAddress().getPort() + "/v1")
                .compare(request("项目名称：城东产业园", "项目名称：城东产业园"));

        assertThat(result.getMethod()).isEqualTo("EDIT");
        assertThat(result.isDegraded()).isTrue();
        assertThat(result.getNotice()).contains("回落编辑距离");
        assertThat(result.getScore()).isEqualByComparingTo("1.0000");
    }

    @Test
    @DisplayName("任一侧文本为空时拒绝比对")
    void rejectsBlankText() {
        assertThatThrownBy(() -> service("").compare(request(" ", "文本")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("两段文本");
    }

    private void start(int status, String body) {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1/embeddings", exchange -> {
                exchange.getRequestBody().readAllBytes();
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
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
