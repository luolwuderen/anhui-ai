package cn.com.css.biz.service;

import cn.com.css.biz.ai.AiConfidenceService;
import cn.com.css.biz.ai.component.SmallModelClient;
import cn.com.css.biz.ai.impl.AiConfidenceServiceImpl;
import cn.com.css.biz.config.AiSimilarityProperties;
import cn.com.css.biz.config.SmallModelProperties;
import cn.com.css.biz.dto.DocClassifyVO;
import cn.com.css.biz.service.impl.DocClassifyServiceImpl;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.mapper.SysDictItemMapper;
import cn.com.css.system.mapper.SysParamMapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

@ExtendWith(MockitoExtension.class)
class DocClassifyServiceTest {

    @Mock
    private SysDictItemMapper dictItemMapper;

    @Mock
    private SysParamMapper paramMapper;

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private DocClassifyService service(String baseUrl) {
        SmallModelProperties properties = new SmallModelProperties();
        properties.setBaseUrl(baseUrl);
        SmallModelClient client = new SmallModelClient(properties, new ObjectMapper());
        AiConfidenceService confidenceService =
                new AiConfidenceServiceImpl(properties, new AiSimilarityProperties(), paramMapper);
        return new DocClassifyServiceImpl(properties, client, new ObjectMapper(), dictItemMapper, confidenceService);
    }

    @Test
    @DisplayName("未部署小模型时按关键词规则分类，命中两个关键词置信度达标")
    void classifiesByRule() {
        DocClassifyVO result = service("").classify("城东项目实施方案（含建设方案）.docx", null);

        assertThat(result.getDocType()).isEqualTo("IMPLEMENT_PLAN");
        assertThat(result.getMethod()).isEqualTo("RULE");
        assertThat(result.getConfidence()).isEqualByComparingTo("0.8000");
        assertThat(result.isManualRequired()).isFalse();
    }

    @Test
    @DisplayName("关键词未命中时归为其他材料并转人工")
    void requestsManualWhenUnknown() {
        DocClassifyVO result = service("").classify("附件1.pdf", "扫描件");

        assertThat(result.getDocType()).isEqualTo("OTHER");
        assertThat(result.isManualRequired()).isTrue();
        assertThat(result.getNotice()).contains("人工");
    }

    @Test
    @DisplayName("接入小模型后按模型返回类型与置信度判定")
    void classifiesByModel() {
        start("{\"choices\":[{\"message\":{\"content\":\"{\\\"type\\\":\\\"LEGAL_OPINION\\\",\\\"confidence\\\":0.91}\"}}]}");

        DocClassifyVO result = service("http://127.0.0.1:" + server.getAddress().getPort() + "/v1")
                .classify("法律审查材料.docx", null);

        assertThat(result.getDocType()).isEqualTo("LEGAL_OPINION");
        assertThat(result.getMethod()).isEqualTo("MODEL");
        assertThat(result.getConfidence()).isEqualByComparingTo("0.9100");
        assertThat(result.isManualRequired()).isFalse();
    }

    @Test
    @DisplayName("材料名称与正文均为空时拒绝分类")
    void rejectsEmptyInput() {
        assertThatThrownBy(() -> service("").classify(" ", null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("材料名称");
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
