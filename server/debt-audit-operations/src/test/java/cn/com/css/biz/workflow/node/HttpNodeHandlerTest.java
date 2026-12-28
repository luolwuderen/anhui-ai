package cn.com.css.biz.workflow.node;

import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HttpNodeHandlerTest {

    private HttpServer server;
    private int port;
    private HttpNodeHandler handler;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        port = server.getAddress().getPort();
        server.createContext("/echo", exchange -> {
            String requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String response = objectMapper.writeValueAsString(Map.of(
                    "ok", true,
                    "method", exchange.getRequestMethod(),
                    "receivedBody", requestBody,
                    "traceHeader", exchange.getRequestHeaders().getFirst("X-Trace")));
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json;charset=utf-8");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.createContext("/error", exchange -> {
            byte[] bytes = "server error".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();

        SysParamMapper mapper = mock(SysParamMapper.class);
        SysParam param = new SysParam();
        param.setParamKey(WorkflowHttpTargetValidator.ALLOWED_HOSTS_KEY);
        param.setParamValue("127.0.0.1");
        when(mapper.selectParams(anyList())).thenReturn(List.of(param));
        handler = new HttpNodeHandler(new WorkflowHttpTargetValidator(mapper), objectMapper);
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private WorkflowNode node(Map<String, Object> config) {
        WorkflowNode node = new WorkflowNode();
        node.setName("HTTP 测试节点");
        node.setConfig(config);
        return node;
    }

    @Test
    @DisplayName("HTTP 节点渲染 URL/头/Body 变量并解析 JSON 响应")
    void sendsRequestAndParsesJson() {
        Map<String, Object> config = Map.of(
                "method", "POST",
                "url", "http://127.0.0.1:" + port + "/echo?q={{q}}",
                "headers", "{\"X-Trace\":\"{{trace}}\"}",
                "bodyType", "json",
                "body", "{\"question\":\"{{q}}\"}",
                "timeoutSeconds", "10");

        Map<String, Object> output = handler.handle(
                node(config), Map.of("q", "hello", "trace", "trace-1"), Map.of());

        assertThat(output.get("httpStatus")).isEqualTo(200);
        assertThat(output.get("httpSuccess")).isEqualTo(true);
        assertThat(output.get("httpBody").toString()).contains("\"ok\":true").contains("hello");
        assertThat(output.get("httpJson")).isInstanceOf(Map.class);
        @SuppressWarnings("unchecked")
        Map<String, Object> json = (Map<String, Object>) output.get("httpJson");
        assertThat(json.get("method")).isEqualTo("POST");
        assertThat(json.get("traceHeader")).isEqualTo("trace-1");
        assertThat(json.get("receivedBody").toString()).contains("hello");
    }

    @Test
    @DisplayName("非 2xx 响应抛出包含状态码和响应体的业务异常")
    void errorStatusThrows() {
        WorkflowNode node = node(Map.of(
                "method", "GET",
                "url", "http://127.0.0.1:" + port + "/error"));

        assertThatThrownBy(() -> handler.handle(node, Map.of(), Map.of()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("500")
                .hasMessageContaining("server error");
    }

    @Test
    @DisplayName("请求头不是合法 JSON 时抛出明确异常")
    void invalidHeadersThrows() {
        WorkflowNode node = node(Map.of(
                "method", "GET",
                "url", "http://127.0.0.1:" + port + "/echo",
                "headers", "not-json"));

        assertThatThrownBy(() -> handler.handle(node, Map.of(), Map.of()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请求头不是合法 JSON");
    }
}
