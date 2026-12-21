package cn.com.css.biz.ai;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 服务连通性探测：按各服务真实契约发起最小请求，未通过时如实返回失败原因。
 * 文档解析服务不提交真实文件，仅验证地址可达，不伪造解析结果。
 */
@Component
public class AiServiceProbe {

    private static final String PROBE_TEXT = "ping";

    private final ObjectMapper objectMapper;
    private final HttpClient client;

    public AiServiceProbe(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(3000))
                .build();
    }

    public Result probeParse(String baseUrl, String apiKey) {
        long started = System.currentTimeMillis();
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(normalize(baseUrl)))
                    .timeout(Duration.ofMillis(5000))
                    .GET();
            if (!blank(apiKey)) {
                builder.header("Authorization", "Bearer " + apiKey.trim());
            }
            HttpResponse<String> response = client.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long elapsed = System.currentTimeMillis() - started;
            if (response.statusCode() >= 500) {
                return new Result(false, elapsed, "解析服务返回 HTTP " + response.statusCode());
            }
            return new Result(true, elapsed,
                    "服务已响应 HTTP " + response.statusCode() + "（未提交真实文件，仅验证地址可达）");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result(false, 0L, "连通性测试被中断");
        } catch (IOException | IllegalArgumentException e) {
            return new Result(false, 0L, "连接失败：" + e.getMessage());
        }
    }

    public Result probeSmallModel(String baseUrl, String apiKey, String model) {
        if (blank(model)) {
            return new Result(false, 0L, "未配置分类模型名");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model.trim());
        body.put("messages", List.of(Map.of("role", "user", "content", PROBE_TEXT)));
        body.put("max_tokens", 8);
        body.put("temperature", 0);
        return post(normalize(baseUrl) + "/chat/completions", apiKey, body, "choices");
    }

    public Result probeSimilarity(String baseUrl, String apiKey, String model) {
        if (blank(model)) {
            return new Result(false, 0L, "未配置向量模型名");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model.trim());
        body.put("input", List.of(PROBE_TEXT));
        return post(normalize(baseUrl) + "/embeddings", apiKey, body, "data/0/embedding");
    }

    /** 向量检索库探测：调用集合列表接口，仅校验地址可达与鉴权通过，不创建集合。 */
    public Result probeMilvus(String baseUrl, String apiKey) {
        long started = System.currentTimeMillis();
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(
                            URI.create(normalize(baseUrl) + "/v2/vectordb/collections/list"))
                    .timeout(Duration.ofMillis(5000))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString("{}", StandardCharsets.UTF_8));
            if (!blank(apiKey)) {
                builder.header("Authorization", "Bearer " + apiKey.trim());
            }
            HttpResponse<String> response = client.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long elapsed = System.currentTimeMillis() - started;
            if (response.statusCode() != 200) {
                return new Result(false, elapsed, "服务返回 HTTP " + response.statusCode());
            }
            JsonNode root = read(response.body());
            int code = root.path("code").asInt(-1);
            if (code != 0) {
                return new Result(false, elapsed,
                        "向量库返回错误码 " + code + "：" + root.path("message").asText(""));
            }
            JsonNode data = root.path("data");
            int count = data.isArray() ? data.size() : 0;
            return new Result(true, elapsed, "连通正常，当前可见集合 " + count + " 个");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result(false, 0L, "连通性测试被中断");
        } catch (IOException | IllegalArgumentException e) {
            return new Result(false, 0L, "连接失败：" + e.getMessage());
        } catch (RuntimeException e) {
            return new Result(false, 0L, "响应解析失败：" + e.getMessage());
        }
    }

    private Result post(String endpoint, String apiKey, Map<String, Object> body, String requiredPath) {
        long started = System.currentTimeMillis();
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofMillis(8000))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(body), StandardCharsets.UTF_8));
            if (!blank(apiKey)) {
                builder.header("Authorization", "Bearer " + apiKey.trim());
            }
            HttpResponse<String> response = client.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long elapsed = System.currentTimeMillis() - started;
            if (response.statusCode() != 200) {
                return new Result(false, elapsed, "服务返回 HTTP " + response.statusCode());
            }
            JsonNode node = locate(read(response.body()), requiredPath);
            boolean valid = node.isArray() ? !node.isEmpty() : !node.isMissingNode() && !node.isNull();
            if (!valid) {
                return new Result(false, elapsed, "服务响应缺少预期字段：" + requiredPath);
            }
            return new Result(true, elapsed, "连通正常");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result(false, 0L, "连通性测试被中断");
        } catch (IOException | IllegalArgumentException e) {
            return new Result(false, 0L, "连接失败：" + e.getMessage());
        } catch (RuntimeException e) {
            return new Result(false, 0L, "响应解析失败：" + e.getMessage());
        }
    }

    /** 按 a/b/0/c 形式定位响应字段，数组下标用数字段表示；包级可见以便单测覆盖。 */
    JsonNode locate(JsonNode node, String path) {
        JsonNode current = node;
        for (String part : path.split("/")) {
            current = current.isArray() && part.matches("\\d+")
                    ? current.path(Integer.parseInt(part))
                    : current.path(part);
        }
        return current;
    }

    private JsonNode read(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (IOException e) {
            throw new IllegalStateException("响应不是合法 JSON");
        }
    }

    private String normalize(String baseUrl) {
        String base = baseUrl == null ? "" : baseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    /** 探测结果：message 直接展示给配置人员。 */
    public record Result(boolean success, long latencyMs, String message) {
    }
}
