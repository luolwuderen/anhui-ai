package cn.com.css.biz.dify;

import cn.com.css.common.exception.BizException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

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
 * 通过 Dify Console API 创建 Workflow 应用和应用级 Service API Key。
 *
 * <p>仅在管理员配置了控制台账号（{@code dify.console.username/password}）时可用；
 * 请求复用 {@link DifyConsoleSession} 的 Cookie/CSRF。响应中的密钥只返回给绑定服务加密落库，
 * 不写日志、不返回前端。
 */
@Component
public class DifyAppProvisionClient {

    private static final Logger log = LoggerFactory.getLogger(DifyAppProvisionClient.class);
    private static final int ERROR_SNIPPET_LIMIT = 300;

    private final DifyConfigProvider configProvider;
    private final DifyConsoleSession consoleSession;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public DifyAppProvisionClient(DifyConfigProvider configProvider,
                                   DifyConsoleSession consoleSession,
                                   ObjectMapper objectMapper) {
        this.configProvider = configProvider;
        this.consoleSession = consoleSession;
        this.objectMapper = objectMapper;
    }

    public CreatedApp createWorkflowApp(String name, String description) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", description == null ? "" : description);
        body.put("mode", "workflow");
        body.put("icon_type", "emoji");
        body.put("icon", "🔄");
        JsonNode response = postConsole("/console/api/apps", body, true);
        String appId = text(response, "id");
        if (appId.isBlank()) {
            throw new BizException("Dify 创建应用成功但未返回应用 ID");
        }
        log.info("已在 Dify 创建工作流应用 appId={}", appId);
        return new CreatedApp(appId, name);
    }

    public String createAppApiKey(String appId) {
        if (appId == null || appId.isBlank()) {
            throw new BizException("缺少 Dify 应用 ID，无法创建 API Key");
        }
        JsonNode response = postConsole("/console/api/apps/" + appId + "/api-keys", Map.of(), true);
        String token = text(response, "token");
        if (token.isBlank()) {
            throw new BizException("Dify 创建应用 API Key 成功但未返回 token");
        }
        return token;
    }

    /**
     * 控制台已有的工作流应用：用于把在 Dify/熵舟侧建好的应用直接接进本系统流程台账，
     * 免去手工抄写应用 ID 与 API Key。
     */
    public List<ConsoleApp> listWorkflowApps() {
        JsonNode response = callConsole("GET", "/console/api/apps?page=1&limit=100", null, true);
        List<ConsoleApp> apps = new ArrayList<>();
        JsonNode data = response.path("data");
        if (!data.isArray()) {
            return apps;
        }
        for (JsonNode item : data) {
            String mode = text(item, "mode");
            String appId = text(item, "id");
            if (appId.isBlank() || !"workflow".equalsIgnoreCase(mode)) {
                continue;
            }
            apps.add(new ConsoleApp(appId, text(item, "name"), text(item, "description"), mode,
                    item.path("updated_at").asLong(0)));
        }
        return apps;
    }

    private JsonNode postConsole(String path, Object body, boolean retryOnUnauthorized) {
        return callConsole("POST", path, body, retryOnUnauthorized);
    }

    private JsonNode callConsole(String method, String path, Object body, boolean retryOnUnauthorized) {
        DifyConfig config = configProvider.current();
        if (!config.enabled()) {
            throw new BizException("Dify 未启用（dify.enabled=false），无法创建或绑定 Dify 应用");
        }
        String root = consoleRoot(config);
        if (root.isEmpty()) {
            throw new BizException("缺少 Dify 控制台地址（dify.console.base-url 或 dify.proxy.target）");
        }
        String cookie = consoleSession.cookieHeader(config);
        if (cookie == null || cookie.isBlank()) {
            throw new BizException("Dify 控制台会话不可用：请检查 dify.console.username/password 及账号创建应用权限，"
                    + "或改为手动绑定已有应用 ID 与 API Key");
        }
        String csrf = consoleSession.csrfToken(config);
        String payload = null;
        if (body != null) {
            try {
                payload = objectMapper.writeValueAsString(body);
            } catch (Exception e) {
                throw new BizException("Dify 开通请求序列化失败：" + e.getMessage());
            }
        }

        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(root + path))
                    .timeout(Duration.ofSeconds(Math.max(10, config.timeoutSeconds())))
                    .header("Accept", "application/json")
                    .header("Cookie", cookie)
                    .header("X-CSRF-Token", csrf == null ? "" : csrf);
            if ("GET".equals(method)) {
                builder.GET();
            } else {
                builder.header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(payload == null ? "{}" : payload,
                                StandardCharsets.UTF_8));
            }
            HttpRequest request = builder.build();
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            if ((status == 401 || status == 403) && retryOnUnauthorized) {
                consoleSession.invalidate();
                String refreshedCookie = consoleSession.cookieHeader(config);
                if (refreshedCookie != null && !refreshedCookie.isBlank()) {
                    return callConsole(method, path, body, false);
                }
            }
            if (status < 200 || status >= 300) {
                String snippet = snippet(response.body());
                log.warn("Dify Console 开通接口失败 {} {}：{}", status, path, snippet);
                throw new BizException("Dify 开通接口返回 " + status + "：" + snippet);
            }
            return objectMapper.readTree(response.body());
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("调用 Dify 开通接口失败：" + e.getMessage());
        }
    }

    private static String consoleRoot(DifyConfig config) {
        String root = config.consoleBaseUrl();
        if (root == null || root.isBlank()) {
            root = config.proxyRoot();
        }
        if (root == null || root.isBlank()) {
            return "";
        }
        return root.endsWith("/") ? root.substring(0, root.length() - 1) : root;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? "" : value.asText("").trim();
    }

    private static String snippet(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        String text = body.trim();
        return text.length() <= ERROR_SNIPPET_LIMIT ? text : text.substring(0, ERROR_SNIPPET_LIMIT) + "…";
    }

    public record CreatedApp(String appId, String name) {
    }

    /** 控制台工作流应用摘要：只取绑定选择需要的字段。 */
    public record ConsoleApp(String appId, String name, String description, String mode, long updatedAt) {
    }
}
