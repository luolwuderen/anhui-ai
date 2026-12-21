package cn.com.css.biz.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IntegratedDebtClientTest {

    private HttpServer server;
    private IntegrationConfigProvider provider;
    private IntegratedDebtClient client;
    private final AtomicReference<String> lastQuery = new AtomicReference<>("");
    private final AtomicReference<String> lastBody = new AtomicReference<>("");
    private final AtomicReference<String> lastAppKey = new AtomicReference<>("");

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        provider = Mockito.mock(IntegrationConfigProvider.class);
        client = new IntegratedDebtClient(provider, new IntegrationSigner(), new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void start() {
        server.start();
        Mockito.when(provider.current()).thenReturn(new IntegrationConfig(
                "http://127.0.0.1:" + server.getAddress().getPort(), "HMAC", "ak-1", "sk-1", 3000, 50, true));
    }

    @Test
    @DisplayName("分页拉取解析 items/total，并携带游标与签名头")
    void shouldFetchPendingProjects() {
        server.createContext("/projects/pending", exchange -> {
            lastQuery.set(exchange.getRequestURI().getQuery());
            lastAppKey.set(exchange.getRequestHeaders().getFirst("X-App-Key"));
            respond(exchange, 200, "{\"code\":0,\"data\":{\"items\":[{\"projectCode\":\"P-1\"}],\"total\":1,\"hasNext\":false}}");
        });
        start();

        IntegrationPage page = client.fetchPendingProjects("2026-12-01 00:00:00", 1, 50);

        assertThat(page.items()).hasSize(1);
        assertThat(page.items().get(0)).containsEntry("projectCode", "P-1");
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.hasNext()).isFalse();
        assertThat(lastQuery.get()).contains("pageNo=1").contains("pageSize=50").contains("updatedAfter=");
        assertThat(lastAppKey.get()).isEqualTo("ak-1");
    }

    @Test
    @DisplayName("鉴权失败归类为 AUTH_FAILED 且不可重试")
    void shouldMapAuthFailure() {
        server.createContext("/projects/pending", exchange -> respond(exchange, 401, "{}"));
        start();

        assertThatThrownBy(() -> client.fetchPendingProjects(null, 1, 10))
                .isInstanceOf(IntegrationException.class)
                .satisfies(error -> {
                    IntegrationException e = (IntegrationException) error;
                    assertThat(e.code()).isEqualTo(IntegrationException.AUTH_FAILED);
                    assertThat(e.retryable()).isFalse();
                });
    }

    @Test
    @DisplayName("限流返回 RATE_LIMITED 并解析 Retry-After")
    void shouldMapRateLimited() {
        server.createContext("/projects/pending", exchange -> {
            exchange.getResponseHeaders().add("Retry-After", "7");
            respond(exchange, 429, "{}");
        });
        start();

        assertThatThrownBy(() -> client.fetchPendingProjects(null, 1, 10))
                .isInstanceOf(IntegrationException.class)
                .satisfies(error -> {
                    IntegrationException e = (IntegrationException) error;
                    assertThat(e.code()).isEqualTo(IntegrationException.RATE_LIMITED);
                    assertThat(e.retryable()).isTrue();
                    assertThat(e.retryAfterSeconds()).isEqualTo(7);
                });
    }

    @Test
    @DisplayName("响应缺少 items 归类为 INVALID_RESPONSE")
    void shouldRejectDirtyPayload() {
        server.createContext("/projects/pending", exchange ->
                respond(exchange, 200, "{\"code\":0,\"data\":{\"total\":2}}"));
        start();

        assertThatThrownBy(() -> client.fetchPendingProjects(null, 1, 10))
                .isInstanceOf(IntegrationException.class)
                .satisfies(error -> assertThat(((IntegrationException) error).code())
                        .isEqualTo(IntegrationException.INVALID_RESPONSE));
    }

    @Test
    @DisplayName("回传解析受理数与回执号")
    void shouldPushResults() {
        server.createContext("/review-results", exchange -> {
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, 200, "{\"code\":0,\"data\":{\"accepted\":2,\"failed\":0,\"receiptNo\":\"R-1\"}}");
        });
        start();

        IntegrationPushAck ack = client.pushResults(List.of(Map.of("runProjectId", 1), Map.of("runProjectId", 2)));

        assertThat(ack.success()).isTrue();
        assertThat(ack.accepted()).isEqualTo(2);
        assertThat(ack.receiptNo()).isEqualTo("R-1");
        assertThat(lastBody.get()).contains("\"items\"").contains("runProjectId");
    }

    @Test
    @DisplayName("未启用或缺少配置时拒绝外呼")
    void shouldRejectWhenNotConfigured() {
        Mockito.when(provider.current()).thenReturn(new IntegrationConfig("", "HMAC", "", "", 3000, 50, false));

        assertThatThrownBy(() -> client.fetchPendingProjects(null, 1, 10))
                .isInstanceOf(IntegrationException.class)
                .satisfies(error -> assertThat(((IntegrationException) error).code())
                        .isEqualTo(IntegrationException.NOT_CONFIGURED));
    }

    private void respond(HttpExchange exchange, int status, String body) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
