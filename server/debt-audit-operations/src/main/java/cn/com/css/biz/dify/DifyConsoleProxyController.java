package cn.com.css.biz.dify;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Dify 编排页同源代理：浏览器访问本站 {@code /dify/**}，由本服务转发到 Dify 站点。
 *
 * <p>解决四个实际问题：
 * <ul>
 *   <li>跨域 iframe：Dify 默认返回 {@code X-Frame-Options}，同源代理后去掉该响应头，页面可嵌入；</li>
 *   <li>免二次登录：配置 {@code dify.console.username/password} 后，代理注入控制台会话 Cookie，
 *       用户只登录本系统即可直接编辑 Dify 工作流；</li>
 *   <li>会话与静态资源：路径、Cookie、查询串原样透传，Dify Web 需按子路径构建（见部署文档）；</li>
 *   <li>端口暴露：浏览器只访问本系统域名，Dify 端口可只监听内网。</li>
 * </ul>
 *
 * <p>转发不做缓冲（逐块 flush），兼容控制台的工作流运行 SSE 事件流；连接超时 5 秒，不设整体读超时，
 * 避免长任务被代理提前掐断。代理关闭或目标缺失时返回 502 与明确提示，不静默回落到本地引擎。
 */
@RestController
@RequestMapping("/dify")
@RequiredArgsConstructor
public class DifyConsoleProxyController {

    private static final Logger log = LoggerFactory.getLogger(DifyConsoleProxyController.class);

    /** 代理路径前缀，与前端嵌入地址、Dify Web 子路径保持一致。 */
    public static final String PREFIX = "/dify";

    private static final int BUFFER_SIZE = 8 * 1024;
    private static final int CONNECT_TIMEOUT_SECONDS = 5;

    /** 由后端注入的会话 Cookie 名（大小写不敏感，兼容 __Host- 前缀）。 */
    private static final Set<String> SESSION_COOKIE_NAMES = Set.of("access_token", "refresh_token", "csrf_token");

    /** RFC 7230 逐跳首部：由代理自己维护，不参与转发。 */
    private static final Set<String> HOP_BY_HOP = Set.of(
            "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "te", "trailer", "transfer-encoding", "upgrade", "host", "content-length");

    private final DifyConfigProvider configProvider;
    private final DifyConsoleSession consoleSession;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(CONNECT_TIMEOUT_SECONDS))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @RequestMapping(value = {"", "/**"},
            method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH,
                    RequestMethod.DELETE, RequestMethod.HEAD, RequestMethod.OPTIONS})
    public void proxy(HttpServletRequest request, HttpServletResponse response) throws IOException {
        DifyConfig config = configProvider.current();
        String base = config.proxyRoot();
        if (base.isEmpty()) {
            writeError(response, HttpServletResponse.SC_BAD_GATEWAY,
                    "Dify 同源代理未就绪：请开启 dify.proxy.enabled 并配置 dify.proxy.target（或 dify.console.base-url）");
            return;
        }
        String url = base + relativePath(request, config.proxyStripPrefix()) + queryString(request);
        URI target;
        try {
            target = URI.create(url);
        } catch (IllegalArgumentException e) {
            writeError(response, HttpServletResponse.SC_BAD_GATEWAY, "代理目标地址非法：" + url);
            return;
        }
        // 配置了控制台账号时注入会话，浏览器无需再登录 Dify；未配置/登录失败则原样透传
        String injected = consoleSession.cookieHeader(config);
        boolean sessionInjected = injected != null && !injected.isBlank();
        String csrfToken = sessionInjected ? consoleSession.csrfToken(config) : "";
        try {
            HttpResponse<InputStream> upstreamResponse = send(target, request, injected, csrfToken);
            if (upstreamResponse.statusCode() == 401 && sessionInjected && isRetryable(request)) {
                // 会话过期（Dify 侧主动登出/刷新失败）：重登一次再试，避免页面跳回登录页
                upstreamResponse.body().close();
                consoleSession.invalidate();
                String refreshed = consoleSession.cookieHeader(config);
                if (refreshed != null && !refreshed.isBlank()) {
                    injected = refreshed;
                    csrfToken = consoleSession.csrfToken(config);
                    upstreamResponse = send(target, request, injected, csrfToken);
                }
            }
            if (sessionInjected) {
                consoleSession.applySetCookie(upstreamResponse.headers().allValues("set-cookie"));
            }
            response.setStatus(upstreamResponse.statusCode());
            copyResponseHeaders(upstreamResponse, response, base, config.proxyStripPrefix(), sessionInjected);
            if (sessionInjected) {
                consoleSession.setCookieHeaders(config).forEach(value -> response.addHeader("Set-Cookie", value));
            }
            try (InputStream body = upstreamResponse.body(); OutputStream out = response.getOutputStream()) {
                byte[] buffer = new byte[BUFFER_SIZE];
                int read;
                while ((read = body.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    // 逐块 flush：控制台运行日志走 SSE，缓冲会看不到实时输出
                    out.flush();
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            writeError(response, HttpServletResponse.SC_BAD_GATEWAY, "Dify 代理请求被中断");
        } catch (IOException e) {
            log.warn("Dify 代理失败 {} {}：{}", request.getMethod(), url, e.getMessage());
            if (!response.isCommitted()) {
                writeError(response, HttpServletResponse.SC_BAD_GATEWAY, "Dify 服务不可达：" + e.getMessage());
            }
        }
    }

    private HttpResponse<InputStream> send(URI target, HttpServletRequest request, String injectedCookie,
                                           String csrfToken) throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(target)
                .method(request.getMethod(), bodyPublisher(request));
        boolean inject = injectedCookie != null && !injectedCookie.isBlank();
        copyRequestHeaders(request, builder, inject, injectedCookie, csrfToken);
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
    }

    /** 只有无副作用且无请求体的方法才自动重登重试，避免重复提交。 */
    private static boolean isRetryable(HttpServletRequest request) {
        String method = request.getMethod() == null ? "" : request.getMethod().toUpperCase(Locale.ROOT);
        return "GET".equals(method) || "HEAD".equals(method);
    }

    /** 去掉上下文路径；按配置决定是否去掉 /dify 前缀。 */
    static String relativePath(HttpServletRequest request, boolean stripPrefix) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        String path = contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)
                ? uri.substring(contextPath.length()) : uri;
        if (stripPrefix && path.startsWith(PREFIX)) {
            path = path.substring(PREFIX.length());
        }
        if (path.isEmpty()) {
            path = "/";
        }
        return path.startsWith("/") ? path : "/" + path;
    }

    private static String queryString(HttpServletRequest request) {
        String query = request.getQueryString();
        return query == null || query.isBlank() ? "" : "?" + query;
    }

    private static HttpRequest.BodyPublisher bodyPublisher(HttpServletRequest request) {
        String method = request.getMethod() == null ? "GET" : request.getMethod().toUpperCase(Locale.ROOT);
        if ("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method)) {
            return HttpRequest.BodyPublishers.noBody();
        }
        return HttpRequest.BodyPublishers.ofInputStream(() -> {
            try {
                return request.getInputStream();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private static void copyRequestHeaders(HttpServletRequest request, HttpRequest.Builder builder,
                                           boolean replaceCookie, String injectedCookie, String csrfToken) {
        List<String> names = request.getHeaderNames() == null
                ? List.of() : java.util.Collections.list(request.getHeaderNames());
        for (String name : names) {
            if (name == null || HOP_BY_HOP.contains(name.toLowerCase(Locale.ROOT))) {
                continue;
            }
            if (replaceCookie && ("cookie".equalsIgnoreCase(name) || "x-csrf-token".equalsIgnoreCase(name))) {
                // 托管会话下浏览器里的旧 Cookie/CSRF 可能来自 8088 直连或上一轮会话；
                // 会话 Cookie 已替换为后端注入值，CSRF 头也必须一起替换，否则 Dify 写接口 401。
                continue;
            }
            java.util.Collections.list(request.getHeaders(name))
                    .forEach(value -> builder.header(name, value));
        }
        if (replaceCookie) {
            builder.header("Cookie", mergeCookie(request.getHeader("Cookie"), injectedCookie));
            if (csrfToken != null && !csrfToken.isBlank()) {
                builder.header("X-CSRF-Token", csrfToken);
            }
        }
    }

    /** 浏览器 Cookie 里去掉 Dify 会话项，再拼上后端注入的会话，避免同名冲突。 */
    static String mergeCookie(String original, String injected) {
        List<String> parts = new ArrayList<>();
        if (original != null && !original.isBlank()) {
            for (String item : original.split(";")) {
                String part = item.trim();
                if (part.isEmpty()) {
                    continue;
                }
                int eq = part.indexOf('=');
                String name = (eq > 0 ? part.substring(0, eq) : part).toLowerCase(Locale.ROOT)
                        .replaceFirst("^__host-", "")
                        .replaceFirst("^__secure-", "");
                if (SESSION_COOKIE_NAMES.contains(name)) {
                    continue;
                }
                parts.add(part);
            }
        }
        if (injected != null && !injected.isBlank()) {
            parts.add(injected);
        }
        return String.join("; ", parts);
    }

    private static void copyResponseHeaders(HttpResponse<InputStream> upstream, HttpServletResponse response,
                                            String base, boolean stripPrefix, boolean sessionInjected) {
        upstream.headers().map().forEach((name, values) -> {
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.startsWith(":") || HOP_BY_HOP.contains(lower) || "x-frame-options".equals(lower)) {
                return;
            }
            for (String value : values) {
                if ("location".equals(lower)) {
                    response.addHeader(name, rewriteLocation(value, base, stripPrefix));
                } else if ("set-cookie".equals(lower)) {
                    if (sessionInjected && isSessionCookie(value)) {
                        // 会话 Cookie 统一由后端回写，保证浏览器与注入值一致
                        continue;
                    }
                    // 去掉 Domain：Cookie 归属本系统域名，避免浏览器按 Dify 域名拒收
                    response.addHeader(name, value.replaceAll("(?i);\\s*Domain=[^;]*", ""));
                } else {
                    response.addHeader(name, value);
                }
            }
        });
    }

    static boolean isSessionCookie(String setCookie) {
        if (setCookie == null) {
            return false;
        }
        int semicolon = setCookie.indexOf(';');
        String pair = semicolon >= 0 ? setCookie.substring(0, semicolon) : setCookie;
        int eq = pair.indexOf('=');
        String name = (eq > 0 ? pair.substring(0, eq) : pair).trim().toLowerCase(Locale.ROOT)
                .replaceFirst("^__host-", "")
                .replaceFirst("^__secure-", "");
        return SESSION_COOKIE_NAMES.contains(name);
    }

    /** 上游绝对地址跳转改写为本站相对地址，保持同源。 */
    static String rewriteLocation(String location, String base, boolean stripPrefix) {
        if (location == null || base == null || base.isEmpty() || !location.startsWith(base)) {
            return location;
        }
        String rest = location.substring(base.length());
        if (rest.isEmpty()) {
            rest = "/";
        }
        return stripPrefix ? PREFIX + rest : rest;
    }

    private static void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":" + status + ",\"message\":\""
                + message.replace("\"", "'") + "\"}");
        response.getWriter().flush();
    }
}
