package cn.com.css.biz.ai.component;

import cn.com.css.biz.config.SmallModelProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.IOException;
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

/**
 * 解析小模型客户端（T04-19/20/21）：统一调用 910B 节点上的 OpenAI 兼容接口，
 * 支持纯文本（分类/敏感词）与图片理解（多模态图表页）两类消息体。
 */
@Component
public class SmallModelClient {

    private final SmallModelProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient client;

    public SmallModelClient(SmallModelProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getTimeoutMs()))
                .build();
    }

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    public String chat(String model, String system, String user) {
        return call(model, system, user, null);
    }

    public String chatWithImage(String model, String system, String user, String imageUrl) {
        return call(model, system, user, imageUrl);
    }

    private String call(String model, String system, String user, String imageUrl) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        List<Map<String, Object>> messages = new ArrayList<>();
        if (system != null && !system.isBlank()) {
            messages.add(Map.of("role", "system", "content", system));
        }
        if (imageUrl == null || imageUrl.isBlank()) {
            messages.add(Map.of("role", "user", "content", user == null ? "" : user));
        } else {
            List<Map<String, Object>> content = new ArrayList<>();
            content.add(Map.of("type", "text", "text", user == null ? "" : user));
            content.add(Map.of("type", "image_url", "image_url", Map.of("url", imageUrl)));
            messages.add(Map.of("role", "user", "content", content));
        }
        body.put("messages", messages);
        body.put("temperature", 0.1);
        body.put("max_tokens", 800);

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(endpoint()))
                .timeout(Duration.ofMillis(properties.getTimeoutMs()))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(write(body), StandardCharsets.UTF_8));
        if (properties.getApiKey() != null && !properties.getApiKey().isBlank()) {
            builder.header("Authorization", "Bearer " + properties.getApiKey().trim());
        }
        HttpResponse<String> response;
        try {
            response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("小模型调用被中断", e);
        } catch (IOException e) {
            throw new IllegalStateException("小模型调用失败：" + e.getMessage(), e);
        }
        if (response.statusCode() != 200) {
            throw new IllegalStateException("小模型服务返回 HTTP " + response.statusCode());
        }
        JsonNode choices = read(response.body()).path("choices");
        if (!choices.isArray() || choices.isEmpty()) {
            throw new IllegalStateException("小模型返回缺少 choices");
        }
        String content = choices.get(0).path("message").path("content").asText("");
        if (content.isBlank()) {
            throw new IllegalStateException("小模型返回内容为空");
        }
        return content.trim();
    }

    private String endpoint() {
        String base = properties.getBaseUrl().trim();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/chat/completions";
    }

    private String write(Map<String, Object> body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new IllegalStateException("小模型请求序列化失败", e);
        }
    }

    private JsonNode read(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (IOException e) {
            throw new IllegalStateException("小模型响应不是合法 JSON", e);
        }
    }
}
