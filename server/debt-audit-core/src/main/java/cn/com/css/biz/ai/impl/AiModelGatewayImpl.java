package cn.com.css.biz.ai.impl;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.AiModelCandidate;
import cn.com.css.biz.ai.exception.AiModelException;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.ai.AiProviderResolver;
import cn.com.css.biz.ai.AiQuotaGuard;
import cn.com.css.biz.ai.AiUsageRecorder;
import cn.com.css.biz.config.AiModelProperties;
import cn.com.css.biz.queue.ResourceQueueService;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@link AiModelGateway} 的默认实现。
 */
@Service
public class AiModelGatewayImpl implements AiModelGateway {

    private static final Logger log = LoggerFactory.getLogger(AiModelGateway.class);
    private static final Pattern THINK = Pattern.compile("<think(?:ing)?>(.*?)</think(?:ing)?>",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    private final AiModelProperties properties;
    private final ObjectMapper objectMapper;
    private final AiUsageRecorder usageRecorder;
    private final AiQuotaGuard quotaGuard;
    private final ResourceQueueService queueService;
    private final AiProviderResolver providerResolver;
    private final HttpClient client;

    public AiModelGatewayImpl(AiModelProperties properties, ObjectMapper objectMapper, AiUsageRecorder usageRecorder,
                          AiQuotaGuard quotaGuard, ResourceQueueService queueService,
                          AiProviderResolver providerResolver) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.usageRecorder = usageRecorder;
        this.quotaGuard = quotaGuard;
        this.queueService = queueService;
        this.providerResolver = providerResolver;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .build();
    }

    @Override
    public boolean isConfigured() {
        return providerResolver.available();
    }

    @Override
    public AiChatResult chat(AiChatScene scene, String system, String user) {
        return chat(scene, system, user, scene.thinking());
    }

    @Override
    public AiChatResult chat(AiChatScene scene, String system, String user, boolean thinking) {
        return withFallback(scene, system, user, thinking, false, null);
    }

    @Override
    public AiChatResult chat(AiChatScene scene, String system, String user, boolean thinking, Long projectId) {
        return withFallback(scene, system, user, thinking, false, projectId);
    }

    @Override
    public AiChatResult chatStream(AiChatScene scene, String system, String user) {
        return withFallback(scene, system, user, scene.thinking(), true, null);
    }

    private AiChatResult withFallback(AiChatScene scene, String system, String user,
                                      boolean thinking, boolean stream, Long projectId) {
        List<AiModelCandidate> candidates = providerResolver.candidates(scene);
        if (candidates.isEmpty()) {
            throw new AiModelException(AiModelException.UNAVAILABLE, "未配置可用模型通道", false, null);
        }
        quotaGuard.acquire();
        AiModelException last = null;
        for (int i = 0; i < candidates.size(); i++) {
            AiModelCandidate candidate = candidates.get(i);
            long start = System.currentTimeMillis();
            try {
                Raw raw = queueService.execute(ResourceQueueService.TYPE_MODEL,
                        () -> stream ? doStream(candidate, thinking, system, user)
                                : doCall(candidate, thinking, system, user));
                long latency = System.currentTimeMillis() - start;
                AiChatResult result = new AiChatResult(scene.name(), candidate.model(), raw.content(), raw.reasoning(),
                        raw.promptTokens(), raw.completionTokens(), raw.reasoningTokens(), raw.totalTokens(),
                        i, latency);
                usageRecorder.record(scene.name(), candidate.model(), i, true, result, null, latency, projectId);
                return result;
            } catch (AiModelException e) {
                long latency = System.currentTimeMillis() - start;
                usageRecorder.record(scene.name(), candidate.model(), i, false, null, e.code(), latency, projectId);
                log.warn("模型调用失败：scene={} provider={} model={} code={} 原因={}",
                        scene, candidate.provider(), candidate.model(), e.code(), e.getMessage());
                if (AiModelException.RATE_LIMITED.equals(e.code())) {
                    quotaGuard.onRateLimited(e.retryAfterSeconds());
                }
                if (!e.isRetryable()) {
                    throw e;
                }
                last = e;
            }
        }
        throw last == null ? new AiModelException(AiModelException.UNAVAILABLE, "无可用模型通道", false, null) : last;
    }

    @Override
    public AiChatResult probe(AiModelCandidate candidate, String system, String user) {
        long start = System.currentTimeMillis();
        Raw raw = queueService.execute(ResourceQueueService.TYPE_MODEL,
                () -> doCall(candidate, false, system, user));
        long latency = System.currentTimeMillis() - start;
        return new AiChatResult("PROBE", candidate.model(), raw.content(), raw.reasoning(),
                raw.promptTokens(), raw.completionTokens(), raw.reasoningTokens(), raw.totalTokens(), 0, latency);
    }

    private Raw doCall(AiModelCandidate candidate, boolean thinking, String system, String user) {
        Map<String, Object> body = body(candidate.model(), thinking, system, user, false);
        HttpResponse<String> response;
        try {
            response = client.send(request(body, candidate),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiModelException(AiModelException.TIMEOUT, "模型调用被中断", true, null);
        } catch (IOException e) {
            throw ioFailure(e);
        }
        ensureOk(response.statusCode(), response.headers());
        JsonNode root = parse(response.body());
        JsonNode choices = root.path("choices");
        if (!choices.isArray() || choices.isEmpty()) {
            throw new AiModelException(AiModelException.BAD_RESPONSE, "模型返回缺少 choices", true, null);
        }
        JsonNode message = choices.get(0).path("message");
        ThinkText text = splitContent(text(message, "content"), text(message, "reasoning_content"));
        if (text.content().isBlank() && text.reasoning().isBlank()) {
            throw new AiModelException(AiModelException.BAD_RESPONSE, "模型返回内容为空", true, null);
        }
        Tokens tokens = tokens(root.path("usage"));
        return new Raw(text.content(), text.reasoning(), tokens.prompt(), tokens.completion(),
                tokens.reasoning(), tokens.total());
    }

    private Raw doStream(AiModelCandidate candidate, boolean thinking, String system, String user) {
        Map<String, Object> body = body(candidate.model(), thinking, system, user, true);
        HttpResponse<InputStream> response;
        try {
            response = client.send(request(body, candidate), HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiModelException(AiModelException.TIMEOUT, "模型流式调用被中断", true, null);
        } catch (IOException e) {
            throw ioFailure(e);
        }
        ensureOk(response.statusCode(), response.headers());
        StringBuilder content = new StringBuilder();
        StringBuilder reasoning = new StringBuilder();
        Tokens tokens = new Tokens(0, 0, 0, 0);
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring(5).trim();
                if ("[DONE]".equals(data)) {
                    break;
                }
                if (data.isEmpty()) {
                    continue;
                }
                JsonNode node = parse(data);
                if (node.path("usage").isObject()) {
                    tokens = tokens(node.path("usage"));
                }
                JsonNode choices = node.path("choices");
                // DeepSeek 末帧 choices 为空，属正常收尾，直接跳过
                if (!choices.isArray() || choices.isEmpty()) {
                    continue;
                }
                JsonNode delta = choices.get(0).path("delta");
                if (delta.hasNonNull("content")) {
                    content.append(delta.get("content").asText());
                }
                if (delta.hasNonNull("reasoning_content")) {
                    reasoning.append(delta.get("reasoning_content").asText());
                }
            }
        } catch (IOException e) {
            throw new AiModelException(AiModelException.UNAVAILABLE, "模型流式响应中断：" + e.getMessage(), true, null);
        }
        ThinkText text = splitContent(content.toString(), reasoning.toString());
        if (text.content().isBlank() && text.reasoning().isBlank()) {
            throw new AiModelException(AiModelException.BAD_RESPONSE, "模型流式返回内容为空", true, null);
        }
        return new Raw(text.content(), text.reasoning(), tokens.prompt(), tokens.completion(),
                tokens.reasoning(), tokens.total());
    }

    private Map<String, Object> body(String model, boolean thinking, String system, String user, boolean stream) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        List<Map<String, String>> messages = new ArrayList<>();
        if (system != null && !system.isBlank()) {
            messages.add(Map.of("role", "system", "content", system));
        }
        messages.add(Map.of("role", "user", "content", user == null ? "" : user));
        body.put("messages", messages);
        body.put("stream", stream);
        body.put("max_tokens", properties.getMaxTokens());
        body.put("temperature", properties.getTemperature());
        applyThinking(body, model, thinking);
        return body;
    }

    /**
     * 三模型思考开关字段不同：Qwen 用 chat_template_kwargs.enable_thinking，DeepSeek 用 thinking.type。
     */
    private void applyThinking(Map<String, Object> body, String model, boolean thinking) {
        String name = model == null ? "" : model.toLowerCase();
        if (name.contains("deepseek")) {
            body.put("thinking", Map.of("type", thinking ? "enabled" : "disabled"));
        } else {
            body.put("chat_template_kwargs", Map.of("enable_thinking", thinking));
        }
    }

    private HttpRequest request(Map<String, Object> body, AiModelCandidate candidate) {
        String raw = candidate.baseUrl() == null ? "" : candidate.baseUrl().trim();
        String base = raw.endsWith("/") ? raw.substring(0, raw.length() - 1) : raw;
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base + "/chat/completions"))
                .timeout(Duration.ofMillis(properties.getRequestTimeoutMs()))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(write(body), StandardCharsets.UTF_8));
        if (candidate.apiKey() != null && !candidate.apiKey().isBlank()) {
            builder.header("Authorization", "Bearer " + candidate.apiKey().trim());
        }
        return builder.build();
    }

    private void ensureOk(int status, java.net.http.HttpHeaders headers) {
        if (status == 200) {
            return;
        }
        if (status == 429) {
            Integer retryAfter = headers.firstValue("Retry-After").map(v -> {
                try {
                    return Integer.parseInt(v.trim());
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }).orElse(null);
            throw new AiModelException(AiModelException.RATE_LIMITED,
                    "模型并发或配额受限（HTTP 429，不排队）", true, retryAfter);
        }
        if (status == 401 || status == 403) {
            throw new AiModelException(AiModelException.UNAUTHORIZED, "模型接入鉴权失败（HTTP " + status + "）", false, null);
        }
        if (status >= 500) {
            throw new AiModelException(AiModelException.UNAVAILABLE, "模型服务不可用（HTTP " + status + "）", true, null);
        }
        throw new AiModelException(AiModelException.BAD_RESPONSE, "模型调用返回 HTTP " + status, false, null);
    }

    private AiModelException ioFailure(IOException e) {
        String message = e.getMessage() == null ? "" : e.getMessage();
        if (message.toLowerCase().contains("timed out") || message.toLowerCase().contains("timeout")) {
            return new AiModelException(AiModelException.TIMEOUT, "模型调用超时：" + message, true, null);
        }
        return new AiModelException(AiModelException.UNAVAILABLE, "模型调用失败：" + message, true, null);
    }

    private JsonNode parse(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (IOException e) {
            throw new AiModelException(AiModelException.BAD_RESPONSE, "模型响应不是合法 JSON", true, null);
        }
    }

    private String write(Map<String, Object> body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new AiModelException(AiModelException.BAD_RESPONSE, "模型请求序列化失败", false, null);
        }
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    /**
     * reasoning 三形态：独立 reasoning_content、正文内 &lt;think&gt; 标签、两者并存（去重）。
     */
    private ThinkText splitContent(String content, String reasoning) {
        String body = content == null ? "" : content;
        StringBuilder reason = new StringBuilder(reasoning == null ? "" : reasoning);
        Matcher matcher = THINK.matcher(body);
        StringBuilder cleaned = new StringBuilder();
        int last = 0;
        while (matcher.find()) {
            cleaned.append(body, last, matcher.start());
            if (reason.indexOf(matcher.group(1).trim()) < 0) {
                reason.append(matcher.group(1).trim());
            }
            last = matcher.end();
        }
        cleaned.append(body.substring(last));
        return new ThinkText(cleaned.toString().trim(), reason.toString().trim());
    }

    private Tokens tokens(JsonNode usage) {
        if (usage == null || !usage.isObject()) {
            return new Tokens(0, 0, 0, 0);
        }
        int prompt = usage.path("prompt_tokens").asInt(0);
        int completion = usage.path("completion_tokens").asInt(0);
        int reasoning = usage.path("completion_tokens_details").path("reasoning_tokens").asInt(0);
        int total = usage.path("total_tokens").asInt(prompt + completion);
        return new Tokens(prompt, completion, reasoning, total);
    }

    private record Raw(String content, String reasoning, int promptTokens, int completionTokens,
                       int reasoningTokens, int totalTokens) {
    }

    private record ThinkText(String content, String reasoning) {
    }

    private record Tokens(int prompt, int completion, int reasoning, int total) {
    }
}
