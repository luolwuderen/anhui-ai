package cn.com.css.biz.ai;

import cn.com.css.biz.ai.component.DocumentParseClient;
import cn.com.css.biz.config.DocumentParseProperties;
import cn.com.css.biz.dto.DocumentParseResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 文档解析客户端契约解析测试：无需真实网络，覆盖响应 JSON → {@link DocumentParseResult} 的映射，
 * 以及调用解析服务时必须使用 HTTP/1.1（避免 h2c 升级请求被服务端丢弃请求体返回 422）。
 */
class DocumentParseClientTest {

    private final DocumentParseClient client =
            new DocumentParseClient(new DocumentParseProperties(), new ObjectMapper());

    @Test
    void shouldCallParseServiceWithHttp11() throws Exception {
        AtomicReference<String> protocol = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/parse", exchange -> {
            protocol.set(exchange.getProtocol());
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = ("{\"pageCount\":2,\"tableCount\":1,\"stampCount\":0,\"textLength\":2,"
                    + "\"confidence\":0.9,\"text\":\"正文\"}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            DocumentParseProperties properties = new DocumentParseProperties();
            properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
            DocumentParseClient http11Client = new DocumentParseClient(properties, new ObjectMapper());

            DocumentParseResult result = http11Client.parse("http://host/1.pdf", "实施方案.pdf", "PDF", "TEXT_LAYER");

            assertThat(protocol.get()).isEqualTo("HTTP/1.1");
            assertThat(requestBody.get()).contains("\"fileUrl\":\"http://host/1.pdf\"");
            assertThat(result.getPageCount()).isEqualTo(2);
            assertThat(result.getTableCount()).isEqualTo(1);
            assertThat(result.getText()).isEqualTo("正文");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void shouldMapFullResponse() {
        String json = "{\"pageCount\":42,\"tableCount\":8,\"stampCount\":1,\"textLength\":58620,"
                + "\"confidence\":0.97,\"text\":\"全文\","
                + "\"blocks\":[{\"page\":1,\"section\":\"一\"}],"
                + "\"tables\":[{\"page\":3,\"rows\":5}],"
                + "\"seals\":[{\"page\":2,\"matched\":true}]}";

        DocumentParseResult r = client.parseBody(json);

        assertThat(r.getPageCount()).isEqualTo(42);
        assertThat(r.getTableCount()).isEqualTo(8);
        assertThat(r.getStampCount()).isEqualTo(1);
        assertThat(r.getTextLength()).isEqualTo(58620);
        assertThat(r.getConfidence()).isEqualByComparingTo("0.97");
        assertThat(r.getText()).isEqualTo("全文");
        assertThat(r.getBlocks()).hasSize(1);
        assertThat(r.getTables()).hasSize(1);
        assertThat(r.getSeals()).hasSize(1);
        assertThat(r.getRawJson()).isEqualTo(json);
    }

    @Test
    void shouldTolerateMissingFields() {
        DocumentParseResult r = client.parseBody("{}");

        assertThat(r.getPageCount()).isNull();
        assertThat(r.getConfidence()).isNull();
        assertThat(r.getBlocks()).isNull();
    }

    @Test
    void shouldRejectInvalidJson() {
        assertThatThrownBy(() -> client.parseBody("not json"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("不是合法 JSON");
    }
}
