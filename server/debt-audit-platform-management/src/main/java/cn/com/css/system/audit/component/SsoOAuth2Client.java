package cn.com.css.system.audit.component;

import cn.com.css.common.exception.BizException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 统一身份认证 OAuth2 / OIDC 授权码模式客户端：
 * 授权码换令牌后，优先调用 userinfo 接口取账号，未配置时回退到解析 id_token 载荷。
 */
@Component
public class SsoOAuth2Client {

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private final ObjectMapper objectMapper = new ObjectMapper();

    public String exchange(OAuth2Context context) {
        TokenResult token = requestToken(context);
        if (context.userinfoUrl() != null && !context.userinfoUrl().isBlank()) {
            return fetchUserinfo(context, token.accessToken());
        }
        if (token.idToken() != null && !token.idToken().isBlank()) {
            return usernameFromIdToken(token.idToken(), context.usernameField());
        }
        throw new BizException("统一身份认证未返回用户信息，请检查 userinfo 接口配置");
    }

    private TokenResult requestToken(OAuth2Context context) {
        if (context.tokenUrl() == null || context.tokenUrl().isBlank()) {
            throw new BizException("统一身份认证未配置令牌接口，请联系管理员");
        }
        Map<String, String> form = new LinkedHashMap<>();
        form.put("grant_type", "authorization_code");
        form.put("code", context.code());
        form.put("redirect_uri", context.redirectUri());
        form.put("client_id", context.clientId());
        if ("POST".equalsIgnoreCase(context.clientAuth())) {
            form.put("client_secret", context.clientSecret());
        }
        String body = form.entrySet().stream()
                .map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
                .collect(Collectors.joining("&"));
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(context.tokenUrl()))
                .timeout(Duration.ofMillis(context.timeoutMs()))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if ("BASIC".equalsIgnoreCase(context.clientAuth())) {
            String raw = context.clientId() + ":" + context.clientSecret();
            builder.header("Authorization", "Basic "
                    + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8)));
        }
        HttpResponse<String> response = send(builder.build(), "统一身份认证令牌获取失败");
        return parseTokenResponse(response.body());
    }

    private String fetchUserinfo(OAuth2Context context, String accessToken) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(context.userinfoUrl()))
                .timeout(Duration.ofMillis(context.timeoutMs()))
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + accessToken)
                .GET()
                .build();
        HttpResponse<String> response = send(request, "统一身份认证用户信息获取失败");
        return extractClaim(response.body(), context.usernameField(), "统一身份认证未返回登录账号");
    }

    private HttpResponse<String> send(HttpRequest request, String errorPrefix) {
        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (Exception e) {
            throw new BizException(errorPrefix + "，认证服务不可用");
        }
        if (response.statusCode() != 200) {
            throw new BizException(errorPrefix + "（HTTP " + response.statusCode() + "）");
        }
        return response;
    }

    public TokenResult parseTokenResponse(String body) {
        JsonNode root = readJson(body);
        JsonNode error = root.get("error");
        if (error != null && !error.isNull() && !error.asText().isBlank()) {
            String description = root.hasNonNull("error_description")
                    ? root.get("error_description").asText() : error.asText();
            throw new BizException("统一身份认证授权失败：" + description);
        }
        String accessToken = text(root, "access_token");
        String idToken = text(root, "id_token");
        if ((accessToken == null || accessToken.isBlank()) && (idToken == null || idToken.isBlank())) {
            throw new BizException("统一身份认证未返回令牌");
        }
        return new TokenResult(accessToken, idToken);
    }

    public String usernameFromIdToken(String idToken, String usernameField) {
        String[] parts = idToken.split("\\.");
        if (parts.length < 2) {
            throw new BizException("统一身份认证令牌格式异常");
        }
        String payload;
        try {
            payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new BizException("统一身份认证令牌格式异常");
        }
        return extractClaim(payload, usernameField, "统一身份认证令牌未包含登录账号");
    }

    public String extractClaim(String body, String usernameField, String errorMessage) {
        JsonNode root = readJson(body);
        String name = (usernameField == null || usernameField.isBlank()) ? "preferred_username" : usernameField.trim();
        JsonNode node = find(root, name);
        if (node == null || node.isNull() || node.asText().isBlank()) {
            throw new BizException(errorMessage);
        }
        return node.asText().trim();
    }

    private JsonNode find(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node != null && !node.isNull()) {
            return node;
        }
        for (String wrapper : new String[]{"data", "result"}) {
            JsonNode child = root.get(wrapper);
            if (child != null && child.isObject()) {
                node = child.get(field);
                if (node != null && !node.isNull()) {
                    return node;
                }
            }
        }
        return null;
    }

    private JsonNode readJson(String body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            if (root == null || root.isNull()) {
                throw new BizException("统一身份认证返回格式异常");
            }
            return root;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("统一身份认证返回格式异常");
        }
    }

    private String text(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return node == null || node.isNull() ? null : node.asText();
    }

    private String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    public record TokenResult(String accessToken, String idToken) {
    }

    public record OAuth2Context(String tokenUrl, String clientId, String clientSecret, String clientAuth,
                                String code, String redirectUri, String userinfoUrl,
                                String usernameField, int timeoutMs) {
    }
}
