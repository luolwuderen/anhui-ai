package cn.com.css.biz.ai;

import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.exception.AiModelException;
import cn.com.css.biz.ai.impl.AiModelGatewayImpl;
import cn.com.css.biz.config.AiModelProperties;
import cn.com.css.biz.config.AiQuotaProperties;
import cn.com.css.biz.queue.impl.ResourceQueueServiceImpl;
import cn.com.css.system.mapper.SysParamMapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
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
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

class AiModelGatewayTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private HttpServer server;
    private final AiUsageRecorder recorder = Mockito.mock(AiUsageRecorder.class);

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Qwen 场景下发 chat_template_kwargs.enable_thinking=false 并记录用量")
    void shouldSendQwenThinkingFlag() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        start(exchange -> {
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            reply(exchange, 200, "{\"choices\":[{\"message\":{\"content\":\"通过\"}}],"
                    + "\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":5,\"total_tokens\":15}}");
        });

        AiChatResult result = gateway("").chat(AiChatScene.INDICATOR, "系统", "用户");

        JsonNode json = MAPPER.readTree(body.get());
        assertThat(json.path("model").asText()).isEqualTo("Qwen3.5");
        assertThat(json.path("chat_template_kwargs").path("enable_thinking").asBoolean()).isFalse();
        assertThat(json.path("stream").asBoolean()).isFalse();
        assertThat(result.content()).isEqualTo("通过");
        assertThat(result.totalTokens()).isEqualTo(15);
        assertThat(result.degraded()).isFalse();
        Mockito.verify(recorder).record(Mockito.eq("INDICATOR"), Mockito.eq("Qwen3.5"), Mockito.eq(0),
                Mockito.eq(true), Mockito.any(), Mockito.isNull(), Mockito.anyLong(), Mockito.isNull());
    }

    @Test
    @DisplayName("DeepSeek 复核场景下发 thinking.type=enabled")
    void shouldSendDeepSeekThinkingFlag() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        start(exchange -> {
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            reply(exchange, 200, "{\"choices\":[{\"message\":{\"content\":\"复核通过\"}}],\"usage\":{}}");
        });

        AiChatResult result = gateway("").chat(AiChatScene.RULE_REVIEW, "系统", "用户");

        JsonNode json = MAPPER.readTree(body.get());
        assertThat(json.path("model").asText()).isEqualTo("DeepSeek-v4");
        assertThat(json.path("thinking").path("type").asText()).isEqualTo("enabled");
        assertThat(result.model()).isEqualTo("DeepSeek-v4");
    }

    @Test
    @DisplayName("思考内容从正文剥离，独立字段与 think 标签并存时去重")
    void shouldStripThinkContent() throws Exception {
        start(exchange -> reply(exchange, 200, "{\"choices\":[{\"message\":{"
                + "\"content\":\"<think>核对一致性</think>判定不通过\","
                + "\"reasoning_content\":\"核对一致性\"}}],\"usage\":{\"completion_tokens\":9,"
                + "\"completion_tokens_details\":{\"reasoning_tokens\":4},\"total_tokens\":19}}"));

        AiChatResult result = gateway("").chat(AiChatScene.RULE_REVIEW, "系统", "用户");

        assertThat(result.content()).isEqualTo("判定不通过");
        assertThat(result.reasoning()).isEqualTo("核对一致性");
        assertThat(result.reasoningTokens()).isEqualTo(4);
    }

    @Test
    @DisplayName("429 时自动降级到备用模型并记录降级层级")
    void shouldDegradeOnRateLimit() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        start(exchange -> {
            exchange.getRequestBody().readAllBytes();
            if (calls.incrementAndGet() == 1) {
                exchange.getResponseHeaders().add("Retry-After", "2");
                reply(exchange, 429, "{\"error\":\"rate limited\"}");
            } else {
                reply(exchange, 200, "{\"choices\":[{\"message\":{\"content\":\"备用模型结果\"}}],\"usage\":{}}");
            }
        });

        AiChatResult result = gateway("").chat(AiChatScene.FRAGMENT, "系统", "用户");

        assertThat(result.degraded()).isTrue();
        assertThat(result.degradedLevel()).isEqualTo(1);
        assertThat(result.model()).isEqualTo("Qwen3-235B-A22B");
        assertThat(result.content()).isEqualTo("备用模型结果");
        Mockito.verify(recorder).record(Mockito.eq("FRAGMENT"), Mockito.eq("Qwen3.5"), Mockito.eq(0),
                Mockito.eq(false), Mockito.isNull(), Mockito.eq(AiModelException.RATE_LIMITED),
                Mockito.anyLong(), Mockito.isNull());
    }

    @Test
    @DisplayName("流式响应末帧 choices 为空不报错，usage 从顶层读取")
    void shouldHandleEmptyChoicesInStream() throws Exception {
        start(exchange -> {
            exchange.getRequestBody().readAllBytes();
            String sse = "data: {\"choices\":[{\"delta\":{\"content\":\"报告\"}}]}\n\n"
                    + "data: {\"choices\":[{\"delta\":{\"content\":\"正文\"}}]}\n\n"
                    + "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":30,\"completion_tokens\":20,"
                    + "\"total_tokens\":50}}\n\n"
                    + "data: [DONE]\n\n";
            byte[] bytes = sse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        AiChatResult result = gateway("").chatStream(AiChatScene.QA, "系统", "用户");

        assertThat(result.content()).isEqualTo("报告正文");
        assertThat(result.totalTokens()).isEqualTo(50);
    }

    @Test
    @DisplayName("鉴权失败不降级重试，直接抛出不可重试异常")
    void shouldNotRetryOnUnauthorized() throws Exception {
        start(exchange -> {
            exchange.getRequestBody().readAllBytes();
            reply(exchange, 401, "{\"error\":\"unauthorized\"}");
        });

        assertThatThrownBy(() -> gateway("").chat(AiChatScene.RULE, "系统", "用户"))
                .isInstanceOf(AiModelException.class)
                .satisfies(e -> {
                    AiModelException ex = (AiModelException) e;
                    assertThat(ex.code()).isEqualTo(AiModelException.UNAUTHORIZED);
                    assertThat(ex.isRetryable()).isFalse();
                });
    }

    private AiModelGateway gateway(String apiKey) {
        AiModelProperties properties = new AiModelProperties();
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
        properties.setApiKey(apiKey);
        properties.setRequestTimeoutMs(5000);
        properties.setStreamTimeoutMs(5000);
        AiQuotaProperties quotaProperties = new AiQuotaProperties();
        quotaProperties.setGuardEnabled(false);
        AiProviderResolver resolver = Mockito.mock(AiProviderResolver.class);
        Mockito.when(resolver.candidates(Mockito.any())).thenAnswer(invocation -> {
            AiChatScene scene = invocation.getArgument(0);
            String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
            List<String> models = switch (scene.modelKey()) {
                case "main" -> List.of("Qwen3-235B-A22B", "DeepSeek-v4", "Qwen3.5");
                case "review" -> List.of("DeepSeek-v4", "Qwen3-235B-A22B", "Qwen3.5");
                default -> List.of("Qwen3.5", "Qwen3-235B-A22B");
            };
            return models.stream().map(model -> new AiModelCandidate("test", base, apiKey, model)).toList();
        });
        return new AiModelGatewayImpl(properties, MAPPER, recorder, new AiQuotaGuard(quotaProperties, null),
                new ResourceQueueServiceImpl(Mockito.mock(SysParamMapper.class)), resolver);
    }

    private void start(com.sun.net.httpserver.HttpHandler handler) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", handler);
        server.start();
    }

    private void reply(HttpExchange exchange, int status, String body) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
