package cn.com.css.biz.dify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DifyAppProvisionClientTest {

    private HttpServer server;
    private DifyAppProvisionClient client;
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        server.createContext("/console/api/apps", exchange -> {
            lastPath.set(exchange.getRequestURI().getPath());
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response;
            if (exchange.getRequestURI().getPath().endsWith("/api-keys")) {
                response = "{\"token\":\"app-secret-token\",\"id\":\"key-1\"}".getBytes(StandardCharsets.UTF_8);
            } else {
                response = "{\"id\":\"app-123\",\"name\":\"流程 (#1)\"}".getBytes(StandardCharsets.UTF_8);
            }
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();

        DifyConfigProvider provider = mock(DifyConfigProvider.class);
        DifyConsoleSession session = mock(DifyConsoleSession.class);
        DifyConfig config = new DifyConfig(
                true, "http://127.0.0.1:" + port, "http://127.0.0.1:" + port + "/v1",
                "global-app", "global-key", "audit", 30, false, "", false, "", "");
        when(provider.current()).thenReturn(config);
        when(session.cookieHeader(config)).thenReturn("session=fake");
        when(session.csrfToken(config)).thenReturn("csrf-fake");
        client = new DifyAppProvisionClient(provider, session, new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("创建 Workflow 应用并从响应取 appId")
    void createApp() {
        DifyAppProvisionClient.CreatedApp app = client.createWorkflowApp("流程 (#1)", "desc");

        assertThat(app.appId()).isEqualTo("app-123");
        assertThat(lastPath.get()).isEqualTo("/console/api/apps");
        assertThat(lastBody.get()).contains("\"mode\":\"workflow\"").contains("流程 (#1)");
    }

    @Test
    @DisplayName("为指定应用创建 API Key 并解析 token")
    void createApiKey() {
        String token = client.createAppApiKey("app-123");

        assertThat(token).isEqualTo("app-secret-token");
        assertThat(lastPath.get()).isEqualTo("/console/api/apps/app-123/api-keys");
    }
}
