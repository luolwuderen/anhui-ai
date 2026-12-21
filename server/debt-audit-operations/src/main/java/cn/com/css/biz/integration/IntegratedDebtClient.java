package cn.com.css.biz.integration;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一体化债务系统客户端骨架：只负责 HTTP、鉴权与错误分类，不做业务字段映射。
 * 契约未确认前按「GET /projects/pending」「POST /review-results」与统一响应体
 * {@code {"code":0,"message":"","data":{...}}} 实现，确认后仅调整本类与适配器。
 */
@Component
public class IntegratedDebtClient {

    private static final Logger log = LoggerFactory.getLogger(IntegratedDebtClient.class);
    private static final TypeReference<List<Map<String, Object>>> ITEM_LIST = new TypeReference<>() {
    };

    private final IntegrationConfigProvider configProvider;
    private final IntegrationSigner signer;
    private final ObjectMapper objectMapper;
    private final HttpClient client;

    public IntegratedDebtClient(IntegrationConfigProvider configProvider, IntegrationSigner signer,
                                ObjectMapper objectMapper) {
        this.configProvider = configProvider;
        this.signer = signer;
        this.objectMapper = objectMapper;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    public boolean isConfigured() {
        return configProvider.current().usable();
    }

    /** 分页拉取待评审项目；cursor 为空表示首次全量。 */
    public IntegrationPage fetchPendingProjects(String cursor, int pageNo, int pageSize) {
        IntegrationConfig config = requireConfig();
        Map<String, String> query = new LinkedHashMap<>();
        query.put("pageNo", String.valueOf(Math.max(1, pageNo)));
        query.put("pageSize", String.valueOf(Math.max(1, Math.min(500, pageSize))));
        if (cursor != null && !cursor.isBlank()) {
            query.put("updatedAfter", cursor.trim());
        }
        UpstreamResponse response = exchange("GET", "/projects/pending", query, null, config);
        JsonNode data = response.data();
        JsonNode items = data.path("items");
        if (!items.isArray()) {
            throw new IntegrationException(IntegrationException.INVALID_RESPONSE,
                    "上游响应缺少 items 数组", false, null, response.requestId());
        }
        List<Map<String, Object>> list = objectMapper.convertValue(items, ITEM_LIST);
        int total = data.path("total").asInt(list.size());
        boolean hasNext = data.has("hasNext") ? data.path("hasNext").asBoolean()
                : (long) pageNo * pageSize < total;
        return new IntegrationPage(list, total, hasNext, response.requestId());
    }

    /** 批量回传评审结果。 */
    public IntegrationPushAck pushResults(List<Map<String, Object>> items) {
        if (items == null || items.isEmpty()) {
            return new IntegrationPushAck(true, 0, 0, "", "无待回传数据", List.of(), "");
        }
        IntegrationConfig config = requireConfig();
        Map<String, Object> body = Map.of("items", items);
        UpstreamResponse response = exchange("POST", "/review-results", Map.of(), body, config);
        JsonNode data = response.data();
        int accepted = data.path("accepted").asInt(items.size());
        int failed = data.path("failed").asInt(0);
        JsonNode errorNode = data.path("errors");
        List<Map<String, Object>> errors = errorNode.isArray()
                ? objectMapper.convertValue(errorNode, ITEM_LIST) : List.of();
        return new IntegrationPushAck(true, accepted, failed, data.path("receiptNo").asText(""),
                data.path("message").asText("回传成功"), errors, response.requestId());
    }

    private IntegrationConfig requireConfig() {
        IntegrationConfig config = configProvider.current();
        if (!config.usable()) {
            throw new IntegrationException(IntegrationException.NOT_CONFIGURED,
                    "未启用一体化对接或缺少接入地址 / 密钥", false, null, "");
        }
        return config;
    }

    private UpstreamResponse exchange(String method, String path, Map<String, String> query,
                                      Object body, IntegrationConfig config) {
        String payload = body == null ? "" : write(body);
        HttpRequest.Builder builder = HttpRequest.newBuilder(buildUri(config.baseUrl(), path, query))
                .timeout(Duration.ofMillis(config.timeoutMs()))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json; charset=utf-8");
        applyAuth(builder, config, payload);
        if ("GET".equals(method)) {
            builder.GET();
        } else {
            builder.POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8));
        }

        HttpResponse<String> response;
        try {
            response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new IntegrationException(IntegrationException.TIMEOUT, "上游请求超时", true, null, "");
        } catch (IOException e) {
            String detail = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            throw new IntegrationException(IntegrationException.REMOTE_ERROR,
                    "上游连接失败：" + detail, true, null, "");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IntegrationException(IntegrationException.REMOTE_ERROR, "上游调用被中断", false, null, "");
        }

        String requestId = response.headers().firstValue("X-Request-Id").orElse("");
        int status = response.statusCode();
        if (status == 401 || status == 403) {
            throw new IntegrationException(IntegrationException.AUTH_FAILED, "上游鉴权失败", false, null, requestId);
        }
        if (status == 429) {
            throw new IntegrationException(IntegrationException.RATE_LIMITED, "上游限流", true,
                    retryAfterSeconds(response), requestId);
        }
        if (status >= 500) {
            throw new IntegrationException(IntegrationException.REMOTE_ERROR, "上游服务异常：" + status,
                    true, null, requestId);
        }
        if (status >= 400) {
            throw new IntegrationException(IntegrationException.REMOTE_ERROR, "上游请求被拒绝：" + status,
                    false, null, requestId);
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(response.body());
        } catch (IOException e) {
            throw new IntegrationException(IntegrationException.INVALID_RESPONSE,
                    "上游响应不是合法 JSON", false, null, requestId);
        }
        if (root == null) {
            throw new IntegrationException(IntegrationException.INVALID_RESPONSE,
                    "上游响应为空", false, null, requestId);
        }
        int bizCode = root.path("code").asInt(0);
        if (bizCode != 0) {
            throw new IntegrationException(IntegrationException.REMOTE_ERROR,
                    root.path("message").asText("上游返回业务错误"), false, null, requestId);
        }
        JsonNode data = root.path("data");
        String traceId = requestId;
        if (traceId.isBlank()) {
            traceId = root.path("requestId").asText("");
        }
        if (traceId.isBlank()) {
            traceId = data.path("requestId").asText("");
        }
        return new UpstreamResponse(data.isMissingNode() ? root : data, traceId);
    }

    /** 上游响应：data 为业务数据节点，requestId 优先取响应头，其次取报文中的追踪号。 */
    private record UpstreamResponse(JsonNode data, String requestId) {
    }

    private void applyAuth(HttpRequest.Builder builder, IntegrationConfig config, String payload) {
        if (config.bearer()) {
            builder.header("Authorization", "Bearer " + config.appSecret());
            return;
        }
        if (config.hmac()) {
            IntegrationSigner.SignedHeaders headers = signer.sign(config.appKey(), config.appSecret(),
                    payload, System.currentTimeMillis() / 1000);
            builder.header("X-App-Key", headers.appKey())
                    .header("X-Timestamp", headers.timestamp())
                    .header("X-Nonce", headers.nonce())
                    .header("X-Signature", headers.signature());
        }
    }

    private URI buildUri(String baseUrl, String path, Map<String, String> query) {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        StringBuilder uri = new StringBuilder(base).append(path);
        if (query != null && !query.isEmpty()) {
            uri.append('?');
            boolean first = true;
            for (Map.Entry<String, String> entry : query.entrySet()) {
                if (!first) {
                    uri.append('&');
                }
                uri.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8))
                        .append('=')
                        .append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
                first = false;
            }
        }
        return URI.create(uri.toString());
    }

    private Integer retryAfterSeconds(HttpResponse<?> response) {
        String value = response.headers().firstValue("Retry-After").orElse("");
        if (value.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String write(Object body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            log.warn("对接请求体序列化失败：{}", e.getMessage());
            throw new IntegrationException(IntegrationException.INVALID_RESPONSE,
                    "请求体序列化失败", false, null, "");
        }
    }
}
