package cn.com.css.biz.dify;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * 同源代理单测：用本地 HttpServer 充当 Dify，验证路径/查询串/Cookie 透传、iframe 头剥离与降级提示。
 */
class DifyConsoleProxyControllerTest {

    private HttpServer server;
    private final AtomicReference<String> receivedUri = new AtomicReference<>();
    private final AtomicReference<String> receivedCookie = new AtomicReference<>();
    private final AtomicReference<String> receivedCsrf = new AtomicReference<>();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            receivedUri.set(exchange.getRequestURI().toString());
            receivedCookie.set(exchange.getRequestHeaders().getFirst("Cookie"));
            receivedCsrf.set(exchange.getRequestHeaders().getFirst("X-CSRF-Token"));
            byte[] body = "dify-page".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
            exchange.getResponseHeaders().add("X-Frame-Options", "SAMEORIGIN");
            exchange.getResponseHeaders().add("Set-Cookie", "dify_session=abc; Domain=127.0.0.1; Path=/");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    @DisplayName("代理透传路径、查询串与 Cookie，并去掉禁止嵌入的响应头")
    void shouldForwardPathAndStripFrameHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/dify/app/app-1/workflow");
        request.setQueryString("tab=run");
        request.addHeader("Cookie", "dify_session=abc");
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller(false).proxy(request, response);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString()).isEqualTo("dify-page");
        assertThat(receivedUri.get()).isEqualTo("/dify/app/app-1/workflow?tab=run");
        assertThat(receivedCookie.get()).isEqualTo("dify_session=abc");
        assertThat(response.getHeader("X-Frame-Options")).isNull();
        assertThat(response.getHeader("Set-Cookie")).isEqualTo("dify_session=abc; Path=/");
    }

    @Test
    @DisplayName("开启前缀剥离时转发路径去掉 /dify")
    void shouldStripPrefixWhenConfigured() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/dify/app/app-1/workflow");
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller(true).proxy(request, response);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(receivedUri.get()).isEqualTo("/app/app-1/workflow");
    }

    @Test
    @DisplayName("代理关闭时返回 502 与配置提示，不发起外部请求")
    void shouldReturnBadGatewayWhenProxyDisabled() throws Exception {
        DifyConfigProvider provider = Mockito.mock(DifyConfigProvider.class);
        when(provider.current()).thenReturn(new DifyConfig(true, "http://dify.local", "http://dify.local/v1",
                "app-1", "k", "debt-audit", 120, false, "", false, ""));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/dify/app/app-1/workflow");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new DifyConsoleProxyController(provider, Mockito.mock(DifyConsoleSession.class)).proxy(request, response);

        assertThat(response.getStatus()).isEqualTo(502);
        assertThat(response.getContentAsString()).contains("dify.proxy.enabled");
    }

    @Test
    @DisplayName("路径规整：保留或剥离 /dify 前缀，根路径回落 /")
    void shouldNormalizePath() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/dify/app/app-1/workflow");
        assertThat(DifyConsoleProxyController.relativePath(request, false)).isEqualTo("/dify/app/app-1/workflow");
        assertThat(DifyConsoleProxyController.relativePath(request, true)).isEqualTo("/app/app-1/workflow");

        MockHttpServletRequest root = new MockHttpServletRequest("GET", "/dify");
        assertThat(DifyConsoleProxyController.relativePath(root, true)).isEqualTo("/");
    }

    @Test
    @DisplayName("上游绝对跳转改写为本站相对地址")
    void shouldRewriteLocationToSameOrigin() {
        assertThat(DifyConsoleProxyController.rewriteLocation(
                "http://dify.local:8088/dify/app/app-1/workflow", "http://dify.local:8088", false))
                .isEqualTo("/dify/app/app-1/workflow");
        assertThat(DifyConsoleProxyController.rewriteLocation(
                "http://dify.local:8088/app/app-1/workflow", "http://dify.local:8088", true))
                .isEqualTo("/dify/app/app-1/workflow");
        assertThat(DifyConsoleProxyController.rewriteLocation("https://other.example/x", "http://dify.local", false))
                .isEqualTo("https://other.example/x");
    }

    private DifyConsoleProxyController controller(boolean stripPrefix) {
        DifyConfigProvider provider = Mockito.mock(DifyConfigProvider.class);
        String target = "http://127.0.0.1:" + server.getAddress().getPort();
        when(provider.current()).thenReturn(new DifyConfig(true, "", "http://dify.local/v1",
                "app-1", "k", "debt-audit", 120, true, target, stripPrefix, ""));
        return new DifyConsoleProxyController(provider, Mockito.mock(DifyConsoleSession.class));
    }

    @Test
    @DisplayName("配置控制台账号后注入会话 Cookie，并回写同一组 Cookie 给浏览器")
    void shouldInjectConsoleSessionCookie() throws Exception {
        DifyConsoleProxyController controller = controllerWithSession();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/dify/console/api/account/profile");
        request.addHeader("Cookie", "theme=dark; access_token=stale");
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.proxy(request, response);

        assertThat(response.getStatus()).isEqualTo(200);
        // 浏览器旧的 Dify 会话被剔除，注入后端缓存的会话；其他 Cookie 保留
        assertThat(receivedCookie.get()).isEqualTo("theme=dark; access_token=fresh; refresh_token=r1; csrf_token=c1");
        assertThat(response.getHeaders("Set-Cookie"))
                .contains("access_token=fresh; Path=/; HttpOnly; SameSite=Lax")
                .contains("csrf_token=c1; Path=/; SameSite=Lax");
    }

    @Test
    @DisplayName("托管会话下覆盖浏览器遗留 CSRF 头，避免与注入 Cookie 不匹配")
    void shouldOverrideStaleBrowserCsrfHeader() throws Exception {
        DifyConsoleProxyController controller = controllerWithSession();
        MockHttpServletRequest request = new MockHttpServletRequest(
                "POST", "/dify/console/api/workspaces/current/model-providers/deepseek/models/credentials");
        request.addHeader("Cookie", "csrf_token=stale-cookie; access_token=stale");
        request.addHeader("X-CSRF-Token", "stale-header");
        request.setContent("{}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.proxy(request, response);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(receivedCsrf.get()).isEqualTo("c1");
        assertThat(receivedCookie.get()).contains("csrf_token=c1").doesNotContain("stale");
    }

    @Test
    @DisplayName("会话 Cookie 合并：剔除同名旧值，保留业务自身 Cookie")
    void shouldMergeCookieHeader() {
        assertThat(DifyConsoleProxyController.mergeCookie(
                "theme=dark; access_token=old; lang=zh", "access_token=new; csrf_token=c"))
                .isEqualTo("theme=dark; lang=zh; access_token=new; csrf_token=c");
        assertThat(DifyConsoleProxyController.mergeCookie(null, "access_token=new")).isEqualTo("access_token=new");
        assertThat(DifyConsoleProxyController.mergeCookie("theme=dark", null)).isEqualTo("theme=dark");
    }

    @Test
    @DisplayName("识别需要由后端统一回写的会话 Cookie")
    void shouldDetectSessionCookie() {
        assertThat(DifyConsoleProxyController.isSessionCookie("access_token=a; Path=/; HttpOnly")).isTrue();
        assertThat(DifyConsoleProxyController.isSessionCookie("__Host-csrf_token=c; Path=/")).isTrue();
        assertThat(DifyConsoleProxyController.isSessionCookie("dify_session=abc; Path=/")).isFalse();
    }

    private DifyConsoleProxyController controllerWithSession() {
        DifyConfigProvider provider = Mockito.mock(DifyConfigProvider.class);
        String target = "http://127.0.0.1:" + server.getAddress().getPort();
        when(provider.current()).thenReturn(new DifyConfig(true, "", "http://dify.local/v1",
                "app-1", "k", "debt-audit", 120, true, target, false, ""));
        DifyConsoleSession session = Mockito.mock(DifyConsoleSession.class);
        when(session.cookieHeader(Mockito.any())).thenReturn("access_token=fresh; refresh_token=r1; csrf_token=c1");
        when(session.csrfToken(Mockito.any())).thenReturn("c1");
        when(session.setCookieHeaders(Mockito.any())).thenReturn(java.util.List.of(
                "access_token=fresh; Path=/; HttpOnly; SameSite=Lax",
                "refresh_token=r1; Path=/; HttpOnly; SameSite=Lax",
                "csrf_token=c1; Path=/; SameSite=Lax"));
        return new DifyConsoleProxyController(provider, session);
    }
}
