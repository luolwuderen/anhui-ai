package cn.com.css.biz.workflow.node;

import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import cn.com.css.common.exception.BizException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * HTTP 请求节点：按配置调用外部 HTTP 接口并把状态码、响应头、响应体和 JSON 解析结果写回上下文。
 *
 * <p>目标地址必须通过 {@link WorkflowHttpTargetValidator} 白名单校验；请求头/URL/Body 支持
 * {@code {{key}}} 变量替换。非 2xx 响应按执行失败处理，交由节点失败策略决定终止、跳过或重试。
 */
@Component
public class HttpNodeHandler implements WorkflowNodeHandler {

    private static final int DEFAULT_TIMEOUT_SECONDS = 30;
    private static final int MIN_TIMEOUT_SECONDS = 1;
    private static final int MAX_TIMEOUT_SECONDS = 120;
    private static final int ERROR_BODY_LIMIT = 500;
    private static final int MAX_HEADER_COUNT = 30;
    private static final int HEADER_VALUE_LIMIT = 500;
    private static final Set<String> METHODS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE");
    private static final Set<String> BODY_METHODS = Set.of("POST", "PUT", "PATCH");
    private static final Set<String> FORBIDDEN_HEADERS = Set.of(
            "host", "connection", "content-length", "transfer-encoding", "upgrade",
            "proxy-connection", "proxy-authorization", "sec-websocket-key",
            "sec-websocket-version", "sec-websocket-extensions", "sec-websocket-accept");

    private final WorkflowHttpTargetValidator targetValidator;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public HttpNodeHandler(WorkflowHttpTargetValidator targetValidator, ObjectMapper objectMapper) {
        this.targetValidator = targetValidator;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.HTTP);
    }

    @Override
    public String label() {
        return "HTTP 请求";
    }

    @Override
    public String description() {
        return "调用 HTTP/HTTPS 接口，支持方法、请求头、JSON/文本请求体、变量替换与响应解析";
    }

    @Override
    public Set<String> produces() {
        return Set.of("httpStatus", "httpBody", "httpJson", "httpHeaders", "httpSuccess");
    }

    @Override
    public String defaultPolicy() {
        return WorkflowNodePolicies.FAIL_FAST;
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input,
                                       Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        Map<String, Object> variables = input == null ? Map.of() : input;

        String rawUrl = WorkflowTemplates.render(NodeSupport.config(node, "url"), variables);
        URI uri = targetValidator.validate(rawUrl);

        String method = resolveMethod(node);
        int timeoutSeconds = resolveTimeout(node);
        Map<String, String> headers = resolveHeaders(node, variables);
        String bodyType = resolveBodyType(node);
        String body = resolveBody(node, variables);

        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(timeoutSeconds));

            boolean hasBody = BODY_METHODS.contains(method) && StringUtils.hasText(body);
            if (hasBody) {
                HttpRequest.BodyPublisher publisher = HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8);
                builder.method(method, publisher);
                if (!containsHeader(headers, "content-type")) {
                    builder.header("Content-Type",
                            "json".equals(bodyType) ? "application/json;charset=utf-8" : "text/plain;charset=utf-8");
                }
            } else if ("POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method)) {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            } else {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            }

            headers.forEach(builder::header);

            HttpResponse<String> response = httpClient.send(
                    builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            String responseBody = response.body() == null ? "" : response.body();

            output.put("httpStatus", status);
            output.put("httpSuccess", status >= 200 && status < 300);
            output.put("httpHeaders", filterResponseHeaders(response.headers().map()));
            output.put("httpBody", NodeSupport.truncate(responseBody, NodeSupport.MAX_TEXT_CHARS));
            output.put("httpBodyTruncated", responseBody.length() > NodeSupport.MAX_TEXT_CHARS);
            Object json = parseJsonIfPossible(responseBody, response.headers().firstValue("content-type").orElse(""));
            if (json != null) {
                output.put("httpJson", json);
            }

            if (status < 200 || status >= 300) {
                String preview = NodeSupport.truncate(responseBody, ERROR_BODY_LIMIT);
                throw new BizException("HTTP 节点请求失败：" + method + " " + uri.getHost()
                        + " 返回状态码 " + status + (preview.isEmpty() ? "" : "，响应：" + preview));
            }
            return output;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("HTTP 节点请求异常：" + method + " " + uri.getHost() + " - " + e.getMessage());
        }
    }

    private String resolveMethod(WorkflowNode node) {
        String method = NodeSupport.config(node, "method");
        method = method == null ? "GET" : method.trim().toUpperCase(Locale.ROOT);
        if (!METHODS.contains(method)) {
            throw new BizException("HTTP 节点不支持的请求方法：" + method);
        }
        return method;
    }

    private int resolveTimeout(WorkflowNode node) {
        Integer configured = NodeSupport.configInt(node, "timeoutSeconds");
        if (configured == null) {
            return DEFAULT_TIMEOUT_SECONDS;
        }
        return Math.max(MIN_TIMEOUT_SECONDS, Math.min(MAX_TIMEOUT_SECONDS, configured));
    }

    private String resolveBodyType(WorkflowNode node) {
        String bodyType = NodeSupport.config(node, "bodyType");
        if (!StringUtils.hasText(bodyType)) {
            return "none";
        }
        String normalized = bodyType.trim().toLowerCase(Locale.ROOT);
        if (!Set.of("none", "json", "text").contains(normalized)) {
            throw new BizException("HTTP 节点不支持的请求体类型：" + bodyType);
        }
        return normalized;
    }

    private String resolveBody(WorkflowNode node, Map<String, Object> variables) {
        Object raw = node.getConfig() == null ? null : node.getConfig().get("body");
        if (raw == null) {
            return "";
        }
        if (raw instanceof String text) {
            return WorkflowTemplates.render(text, variables);
        }
        try {
            return objectMapper.writeValueAsString(raw);
        } catch (Exception e) {
            throw new BizException("HTTP 节点请求体无法序列化为 JSON：" + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> resolveHeaders(WorkflowNode node, Map<String, Object> variables) {
        Object raw = node.getConfig() == null ? null : node.getConfig().get("headers");
        if (raw == null) {
            return new LinkedHashMap<>();
        }
        Map<String, Object> headerMap;
        if (raw instanceof Map<?, ?> map) {
            headerMap = new LinkedHashMap<>();
            map.forEach((key, value) -> headerMap.put(String.valueOf(key), value));
        } else {
            String text = WorkflowTemplates.render(String.valueOf(raw), variables);
            if (!StringUtils.hasText(text)) {
                return new LinkedHashMap<>();
            }
            try {
                headerMap = objectMapper.readValue(text, new TypeReference<LinkedHashMap<String, Object>>() {
                });
            } catch (Exception e) {
                throw new BizException("HTTP 节点请求头不是合法 JSON 对象：" + e.getMessage());
            }
        }

        Map<String, String> result = new LinkedHashMap<>();
        headerMap.forEach((key, value) -> {
            if (!StringUtils.hasText(key) || value == null) {
                return;
            }
            String name = key.trim();
            if (FORBIDDEN_HEADERS.contains(name.toLowerCase(Locale.ROOT))) {
                throw new BizException("HTTP 节点不允许手动设置请求头：" + name);
            }
            String rendered = WorkflowTemplates.render(String.valueOf(value), variables);
            result.put(name, rendered);
        });
        return result;
    }

    private static boolean containsHeader(Map<String, String> headers, String name) {
        return headers.keySet().stream().anyMatch(key -> key.equalsIgnoreCase(name));
    }

    private Map<String, String> filterResponseHeaders(Map<String, List<String>> headers) {
        Map<String, String> result = new LinkedHashMap<>();
        int count = 0;
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            if (count++ >= MAX_HEADER_COUNT) {
                break;
            }
            List<String> values = entry.getValue();
            if (values == null || values.isEmpty()) {
                continue;
            }
            String joined = String.join(", ", values);
            result.put(entry.getKey(), NodeSupport.truncate(joined, HEADER_VALUE_LIMIT));
        }
        return result;
    }

    private Object parseJsonIfPossible(String body, String contentType) {
        if (!StringUtils.hasText(body)) {
            return null;
        }
        String trimmed = body.trim();
        boolean looksJson = contentType != null && contentType.toLowerCase(Locale.ROOT).contains("json")
                || (trimmed.startsWith("{") && trimmed.endsWith("}"))
                || (trimmed.startsWith("[") && trimmed.endsWith("]"));
        if (!looksJson) {
            return null;
        }
        try {
            return objectMapper.readValue(trimmed, Object.class);
        } catch (Exception ignored) {
            return null;
        }
    }
}
