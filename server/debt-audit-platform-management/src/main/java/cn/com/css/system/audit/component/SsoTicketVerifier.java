package cn.com.css.system.audit.component;

import cn.com.css.common.exception.BizException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 生产模式（REDIRECT）下的票据校验：以 appId + ticket 调用统一身份认证平台的校验接口，
 * 换取登录账号。接口地址、账号字段均可通过参数配置，适配省平台不同返回结构。
 */
@Component
public class SsoTicketVerifier {

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private final ObjectMapper objectMapper = new ObjectMapper();

    public String verify(String verifyUrl, String appId, String ticket, String usernameField, int timeoutMs) {
        String body;
        try {
            Map<String, String> payload = new LinkedHashMap<>();
            payload.put("appId", appId);
            payload.put("ticket", ticket);
            body = objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new BizException("统一身份认证票据请求构建失败");
        }
        HttpResponse<String> response;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(verifyUrl))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (Exception e) {
            throw new BizException("统一身份认证票据校验服务不可用，请稍后重试");
        }
        if (response.statusCode() != 200) {
            throw new BizException("统一身份认证票据校验失败（HTTP " + response.statusCode() + "）");
        }
        return extractUsername(response.body(), usernameField);
    }

    public String extractUsername(String body, String usernameField) {
        JsonNode root;
        try {
            root = objectMapper.readTree(body);
        } catch (Exception e) {
            throw new BizException("统一身份认证票据校验返回格式异常");
        }
        if (root == null || root.isNull()) {
            throw new BizException("统一身份认证票据校验返回为空");
        }
        Boolean success = readSuccess(root);
        if (Boolean.FALSE.equals(success)) {
            throw new BizException(message(root, "统一身份认证票据校验未通过"));
        }
        String code = readCode(root);
        if (code != null && !code.isBlank() && !"0".equals(code) && !"200".equals(code)
                && !"SUCCESS".equalsIgnoreCase(code)) {
            throw new BizException(message(root, "统一身份认证票据校验未通过"));
        }
        JsonNode node = find(root, usernameField);
        if (node == null || node.isNull() || node.asText().isBlank()) {
            throw new BizException("统一身份认证票据校验未返回登录账号");
        }
        return node.asText().trim();
    }

    private JsonNode find(JsonNode root, String field) {
        String name = (field == null || field.isBlank()) ? "username" : field.trim();
        JsonNode node = root.get(name);
        if (node != null && !node.isNull()) {
            return node;
        }
        for (String wrapper : new String[]{"data", "result"}) {
            JsonNode child = root.get(wrapper);
            if (child != null && child.isObject()) {
                node = child.get(name);
                if (node != null && !node.isNull()) {
                    return node;
                }
            }
        }
        return null;
    }

    private Boolean readSuccess(JsonNode root) {
        for (String key : new String[]{"success", "ok"}) {
            JsonNode node = root.get(key);
            if (node != null && !node.isNull()) {
                if (node.isBoolean()) {
                    return node.asBoolean();
                }
                String text = node.asText();
                if ("true".equalsIgnoreCase(text)) {
                    return true;
                }
                if ("false".equalsIgnoreCase(text)) {
                    return false;
                }
            }
        }
        return null;
    }

    private String readCode(JsonNode root) {
        for (String key : new String[]{"code", "errcode", "status"}) {
            JsonNode node = root.get(key);
            if (node != null && !node.isNull() && (node.isNumber() || node.isTextual())) {
                return node.asText();
            }
        }
        return null;
    }

    private String message(JsonNode root, String defaultMessage) {
        for (String key : new String[]{"message", "msg", "errorMsg"}) {
            JsonNode node = root.get(key);
            if (node != null && node.isTextual() && !node.asText().isBlank()) {
                return node.asText();
            }
        }
        return defaultMessage;
    }
}
