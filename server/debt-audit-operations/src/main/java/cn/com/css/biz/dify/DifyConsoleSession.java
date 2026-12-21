package cn.com.css.biz.dify;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Dify 控制台会话：用配置里的控制台账号登录一次，缓存令牌，供同源代理注入 Cookie。
 *
 * <p>目的：用户只登录本系统，进入编排页即可直接使用 Dify 工作流界面，不再看到 Dify 登录页。
 * 代理层的做法是——浏览器请求 {@code /dify/**} 时，后端把 {@code access_token}/{@code refresh_token}/
 * {@code csrf_token} 注入到转发请求的 Cookie 里，并把同一组 Cookie 回写给浏览器，
 * 这样前端读取的 CSRF 值与后端注入值始终一致。
 *
 * <p>凭据只从 {@code sys_param}（{@code dify.console.username}/{@code dify.console.password}）读取，
 * 不写日志、不出现在接口响应里。未配置账号或登录失败时返回 {@code null}，
 * 代理退回「需要用户在 iframe 内登录 Dify」的行为，不影响页面本身可用。
 */
@Component
@RequiredArgsConstructor
public class DifyConsoleSession {

    private static final Logger log = LoggerFactory.getLogger(DifyConsoleSession.class);

    /** Dify 1.21 把会话放在这三个 Cookie 里；HTTPS 下可能带 __Host- 前缀。 */
    private static final Set<String> TOKEN_COOKIES = Set.of("access_token", "refresh_token", "csrf_token");
    private static final String LOGIN_PATH = "/console/api/login";
    private static final Duration FALLBACK_TTL = Duration.ofMinutes(45);
    private static final Duration EXPIRY_SKEW = Duration.ofMinutes(2);

    private final DifyConfigProvider configProvider;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private final ObjectMapper objectMapper = new ObjectMapper();

    private volatile Session cached;

    /** 注入用的 Cookie 头；未配置账号或登录失败返回 null。 */
    public String cookieHeader(DifyConfig config) {
        Session session = current(config);
        return session == null ? null : session.cookieHeader();
    }

    /** 当前会话的 CSRF 令牌：浏览器未带请求头时由代理补齐，保持与 Cookie 一致。 */
    public String csrfToken(DifyConfig config) {
        Session session = current(config);
        return session == null ? "" : session.csrfToken();
    }

    /** 会话是否可用（前端状态展示可选使用）。 */
    public boolean available(DifyConfig config) {
        return current(config) != null;
    }

    /** 上游下发的新令牌（登录、刷新、轮换）同步进缓存，保持代理注入值与浏览器一致。 */
    public void applySetCookie(List<String> setCookies) {
        if (setCookies == null || setCookies.isEmpty()) {
            return;
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (String header : setCookies) {
            String pair = header == null ? "" : header.split(";", 2)[0].trim();
            int eq = pair.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String name = tokenName(pair.substring(0, eq).trim());
            if (name != null) {
                values.put(name, pair.substring(eq + 1).trim());
            }
        }
        if (values.isEmpty()) {
            return;
        }
        synchronized (this) {
            Session previous = cached;
            String access = values.getOrDefault("access_token",
                    previous == null ? "" : previous.accessToken());
            String refresh = values.getOrDefault("refresh_token",
                    previous == null ? "" : previous.refreshToken());
            String csrf = values.getOrDefault("csrf_token",
                    previous == null ? "" : previous.csrfToken());
            cached = new Session(access, refresh, csrf, expiryOf(access));
        }
    }

    /** 令牌失效时清空缓存，下次请求重新登录。 */
    public void invalidate() {
        cached = null;
    }

    /**
     * 回写给浏览器的会话 Cookie：access/refresh 为 HttpOnly，csrf 供前端读取后放进请求头，
     * 与注入给 Dify 的值保持完全一致。
     */
    public List<String> setCookieHeaders(DifyConfig config) {
        Session session = current(config);
        if (session == null) {
            return List.of();
        }
        List<String> headers = new ArrayList<>();
        if (!session.accessToken().isEmpty()) {
            headers.add("access_token=" + session.accessToken() + "; Path=/; HttpOnly; SameSite=Lax");
        }
        if (!session.refreshToken().isEmpty()) {
            headers.add("refresh_token=" + session.refreshToken() + "; Path=/; HttpOnly; SameSite=Lax");
        }
        if (!session.csrfToken().isEmpty()) {
            headers.add("csrf_token=" + session.csrfToken() + "; Path=/; SameSite=Lax");
        }
        return headers;
    }

    synchronized Session current(DifyConfig config) {
        Session session = cached;
        if (session != null && !session.expired()) {
            return session;
        }
        return login(config);
    }

    private Session login(DifyConfig config) {
        DifyConfigProvider.ConsoleCredential credential = configProvider.consoleCredential();
        if (!credential.configured()) {
            return null;
        }
        String base = config.consoleBaseUrl().isBlank() ? config.proxyRoot() : config.consoleBaseUrl();
        if (base == null || base.isBlank()) {
            return null;
        }
        String root = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        String body = "{\"email\":" + quote(credential.username())
                + ",\"password\":" + quote(Base64.getEncoder().encodeToString(
                        credential.password().getBytes(StandardCharsets.UTF_8)))
                + ",\"remember_me\":true,\"language\":\"zh-Hans\"}";
        HttpRequest loginRequest = HttpRequest.newBuilder(URI.create(root + LOGIN_PATH))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(loginRequest,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                log.warn("Dify 控制台自动登录失败：HTTP {}，编排页将要求手动登录 Dify", response.statusCode());
                return null;
            }
            Session session = fromSetCookie(response.headers().allValues("set-cookie"));
            if (session == null || session.accessToken().isEmpty()) {
                log.warn("Dify 控制台自动登录未返回会话 Cookie，编排页将要求手动登录 Dify");
                return null;
            }
            cached = session;
            log.info("Dify 控制台会话已建立，有效期内嵌入编排页无需登录");
            return session;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            log.warn("Dify 控制台自动登录异常：{}，编排页将要求手动登录 Dify", e.getMessage());
            return null;
        }
    }

    private Session fromSetCookie(List<String> setCookies) {
        if (setCookies == null || setCookies.isEmpty()) {
            return null;
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (String header : setCookies) {
            String pair = header == null ? "" : header.split(";", 2)[0].trim();
            int eq = pair.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String name = tokenName(pair.substring(0, eq).trim());
            if (name != null) {
                values.put(name, pair.substring(eq + 1).trim());
            }
        }
        if (values.isEmpty()) {
            return null;
        }
        String access = values.getOrDefault("access_token", "");
        return new Session(access, values.getOrDefault("refresh_token", ""),
                values.getOrDefault("csrf_token", ""), expiryOf(access));
    }

    /** 去掉 __Host-/__Secure- 前缀后比对三个会话 Cookie 名。 */
    private static String tokenName(String rawName) {
        String name = rawName.toLowerCase(Locale.ROOT)
                .replaceFirst("^__host-", "")
                .replaceFirst("^__secure-", "");
        return TOKEN_COOKIES.contains(name) ? name : null;
    }

    /** 从 JWT 的 exp 推算有效期；解析失败用保守默认值。 */
    private Instant expiryOf(String accessToken) {
        Instant fallback = Instant.now().plus(FALLBACK_TTL);
        if (accessToken == null || accessToken.isEmpty()) {
            return fallback;
        }
        String[] parts = accessToken.split("\\.");
        if (parts.length < 2) {
            return fallback;
        }
        try {
            byte[] payload = Base64.getUrlDecoder().decode(parts[1]);
            JsonNode node = objectMapper.readTree(payload);
            long exp = node.path("exp").asLong(0);
            if (exp <= 0) {
                return fallback;
            }
            return Instant.ofEpochSecond(exp).minus(EXPIRY_SKEW);
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String quote(String value) {
        return "\"" + (value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"")) + "\"";
    }

    /** 会话快照：三个令牌 + 过期时间，不可变。 */
    record Session(String accessToken, String refreshToken, String csrfToken, Instant expiresAt) {

        boolean expired() {
            return expiresAt == null || Instant.now().isAfter(expiresAt);
        }

        String cookieHeader() {
            StringBuilder builder = new StringBuilder();
            append(builder, "access_token", accessToken);
            append(builder, "refresh_token", refreshToken);
            append(builder, "csrf_token", csrfToken);
            return builder.toString();
        }

        private static void append(StringBuilder builder, String name, String value) {
            if (value == null || value.isEmpty()) {
                return;
            }
            if (!builder.isEmpty()) {
                builder.append("; ");
            }
            builder.append(name).append('=').append(value);
        }
    }
}
