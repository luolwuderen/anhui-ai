package cn.com.css.biz.ai.component;

import cn.com.css.biz.config.AiSimilarityProperties;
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
 * 文本向量化客户端（T04-12 / T04-13）：复用 bge-small-zh 语义向量服务（OpenAI 兼容 /embeddings），
 * 供知识库片段向量化与混合检索使用。未配置 app.ai.similarity.base-url 时 isConfigured() 为 false，
 * 调用方应回落纯关键词检索，不得伪造向量结果。
 */
@Component
public class EmbeddingClient {

    private final AiSimilarityProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient client;

    public EmbeddingClient(AiSimilarityProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getTimeoutMs()))
                .build();
    }

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    public String model() {
        return properties.getModel();
    }

    /**
     * 批量向量化，返回值与入参顺序一一对应；任一条目缺失向量即视为失败。
     */
    public List<List<Double>> embed(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.getModel());
        body.put("input", texts);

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
            throw new IllegalStateException("向量化调用被中断", e);
        } catch (IOException e) {
            throw new IllegalStateException("向量化调用失败：" + e.getMessage(), e);
        }
        if (response.statusCode() != 200) {
            throw new IllegalStateException("向量服务返回 HTTP " + response.statusCode());
        }
        return parseEmbeddings(response.body(), texts.size());
    }

    /** 响应体解析，包级可见以便单测覆盖契约（无需真实网络）。 */
    public List<List<Double>> parseEmbeddings(String json, int expected) {
        JsonNode data = read(json).path("data");
        if (!data.isArray() || data.size() < expected) {
            throw new IllegalStateException("向量服务返回条目数与入参不一致");
        }
        List<List<Double>> vectors = new ArrayList<>();
        for (int i = 0; i < expected; i++) {
            JsonNode embedding = data.get(i).path("embedding");
            if (!embedding.isArray() || embedding.isEmpty()) {
                throw new IllegalStateException("向量服务返回第 " + (i + 1) + " 条缺少 embedding");
            }
            List<Double> vector = new ArrayList<>(embedding.size());
            for (JsonNode value : embedding) {
                vector.add(value.asDouble());
            }
            vectors.add(vector);
        }
        return vectors;
    }

    /** 余弦相似度，归一到 [0,1]（负相关记 0）。 */
    public static double cosine(List<Double> left, List<Double> right) {
        if (left == null || right == null || left.isEmpty() || right.isEmpty()) {
            return 0;
        }
        int size = Math.min(left.size(), right.size());
        double dot = 0;
        double leftNorm = 0;
        double rightNorm = 0;
        for (int i = 0; i < size; i++) {
            double a = left.get(i);
            double b = right.get(i);
            dot += a * b;
            leftNorm += a * a;
            rightNorm += b * b;
        }
        if (leftNorm == 0 || rightNorm == 0) {
            return 0;
        }
        return Math.max(0, Math.min(1, dot / (Math.sqrt(leftNorm) * Math.sqrt(rightNorm))));
    }

    private String endpoint() {
        String base = properties.getBaseUrl().trim();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/embeddings";
    }

    private String write(Map<String, Object> body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new IllegalStateException("向量化请求序列化失败", e);
        }
    }

    private JsonNode read(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (IOException e) {
            throw new IllegalStateException("向量服务响应不是合法 JSON", e);
        }
    }
}
