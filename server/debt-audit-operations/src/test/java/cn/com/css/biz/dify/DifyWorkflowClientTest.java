package cn.com.css.biz.dify;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DifyWorkflowClientTest {

    private HttpServer server;
    private DifyWorkflowClient client;
    private final AtomicReference<String> lastPath = new AtomicReference<>("");
    private final AtomicReference<String> lastAuth = new AtomicReference<>("");
    private final AtomicReference<String> lastBody = new AtomicReference<>("");

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        client = new DifyWorkflowClient(new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private DifyConfig config() {
        return new DifyConfig(true, "http://127.0.0.1:" + server.getAddress().getPort(),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1", "app-1", "app-key", "debt-audit", 30,
                false, "", false, "");
    }

    @Test
    @DisplayName("运行工作流：携带 Bearer 密钥与阻塞模式，返回原始响应")
    void shouldRunWorkflowInBlockingMode() {
        server.createContext("/v1/workflows/run", exchange -> {
            lastPath.set(exchange.getRequestURI().getPath());
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, 200, "{\"task_id\":\"t-1\",\"workflow_run_id\":\"r-1\",\"data\":{\"status\":\"succeeded\","
                    + "\"outputs\":{\"summary\":\"ok\"},\"total_tokens\":12,\"total_steps\":2}}");
        });
        server.start();

        JsonNode response = client.runWorkflow(config(), Map.of("projectCode", "P-1"));

        assertThat(lastPath.get()).isEqualTo("/v1/workflows/run");
        assertThat(lastAuth.get()).isEqualTo("Bearer app-key");
        assertThat(lastBody.get()).contains("\"response_mode\":\"blocking\"").contains("P-1")
                .contains("\"user\":\"debt-audit\"");
        assertThat(response.path("task_id").asText()).isEqualTo("t-1");
        assertThat(response.path("data").path("outputs").path("summary").asText()).isEqualTo("ok");
    }

    @Test
    @DisplayName("401 归类为密钥无效，提示检查应用密钥")
    void shouldClassifyUnauthorized() {
        server.createContext("/v1/workflows/run", exchange ->
                respond(exchange, 401, "{\"code\":\"unauthorized\",\"message\":\"Access token is invalid\"}"));
        server.start();

        assertThatThrownBy(() -> client.runWorkflow(config(), Map.of()))
                .isInstanceOf(DifyClientException.class)
                .hasMessageContaining("Dify 拒绝访问")
                .hasMessageContaining("密钥");
    }

    @Test
    @DisplayName("连通性探测读取应用参数")
    void shouldFetchParameters() {
        server.createContext("/v1/parameters", exchange ->
                respond(exchange, 200, "{\"user_input_form\":[{\"text-input\":{\"variable\":\"projectCode\"}}]}"));
        server.start();

        JsonNode parameters = client.parameters(config());

        assertThat(parameters.path("user_input_form")).hasSize(1);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
