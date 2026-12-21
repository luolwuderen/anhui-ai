package cn.com.css.biz.dify;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * 控制台会话单测：用本地 HttpServer 充当 Dify 登录接口，
 * 验证令牌解析、缓存复用、账号缺失与登录失败时的降级。
 */
class DifyConsoleSessionTest {

    private HttpServer server;
    private final AtomicInteger loginCount = new AtomicInteger();
    private volatile int loginStatus = 200;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/console/api/login", exchange -> {
            loginCount.incrementAndGet();
            if (loginStatus != 200) {
                exchange.sendResponseHeaders(loginStatus, -1);
                exchange.close();
                return;
            }
            String jwt = fakeJwt(System.currentTimeMillis() / 1000 + 3600);
            exchange.getResponseHeaders().add("Set-Cookie", "__Host-access_token=" + jwt + "; Path=/; HttpOnly");
            exchange.getResponseHeaders().add("Set-Cookie", "__Host-refresh_token=r1; Path=/; HttpOnly");
            exchange.getResponseHeaders().add("Set-Cookie", "__Host-csrf_token=c1; Path=/");
            byte[] body = "{\"result\":\"success\"}".getBytes(StandardCharsets.UTF_8);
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
    @DisplayName("登录成功时注入三个会话 Cookie，并在有效期内复用缓存")
    void shouldCacheConsoleSession() {
        DifyConsoleSession session = session(new DifyConfigProvider.ConsoleCredential("admin@x.local", "pw"));

        String first = session.cookieHeader(config());

        assertThat(first).contains("access_token=").contains("refresh_token=r1").contains("csrf_token=c1");
        assertThat(session.cookieHeader(config())).isEqualTo(first);
        assertThat(loginCount.get()).isEqualTo(1);
        assertThat(session.setCookieHeaders(config()))
                .anyMatch(header -> header.startsWith("csrf_token=c1; Path=/; SameSite=Lax"))
                .anyMatch(header -> header.contains("HttpOnly"));
    }

    @Test
    @DisplayName("未配置控制台账号时不发请求，代理退回手动登录")
    void shouldSkipWhenCredentialMissing() {
        DifyConsoleSession session = session(new DifyConfigProvider.ConsoleCredential("", ""));

        assertThat(session.cookieHeader(config())).isNull();
        assertThat(loginCount.get()).isZero();
    }

    @Test
    @DisplayName("登录失败返回 null，不抛异常，不影响页面可用")
    void shouldDegradeWhenLoginFails() {
        loginStatus = 401;
        DifyConsoleSession session = session(new DifyConfigProvider.ConsoleCredential("admin@x.local", "bad"));

        assertThat(session.cookieHeader(config())).isNull();
        assertThat(session.available(config())).isFalse();
    }

    @Test
    @DisplayName("上游刷新令牌后同步缓存，保持浏览器与注入值一致")
    void shouldSyncRefreshedToken() {
        DifyConsoleSession session = session(new DifyConfigProvider.ConsoleCredential("admin@x.local", "pw"));
        session.cookieHeader(config());

        session.applySetCookie(java.util.List.of(
                "access_token=" + fakeJwt(System.currentTimeMillis() / 1000 + 3600) + "; Path=/",
                "csrf_token=c2; Path=/"));

        assertThat(session.cookieHeader(config())).contains("csrf_token=c2");
    }

    private DifyConsoleSession session(DifyConfigProvider.ConsoleCredential credential) {
        DifyConfigProvider provider = Mockito.mock(DifyConfigProvider.class);
        when(provider.consoleCredential()).thenReturn(credential);
        return new DifyConsoleSession(provider);
    }

    private DifyConfig config() {
        return new DifyConfig(true, "http://127.0.0.1:" + server.getAddress().getPort(),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                "app-1", "k", "debt-audit", 120, true, "", false, "");
    }

    /** 构造仅带 exp 的假 JWT，用于验证过期时间解析。 */
    private static String fakeJwt(long exp) {
        Base64.Encoder url = Base64.getUrlEncoder().withoutPadding();
        String header = url.encodeToString("{\"alg\":\"HS256\"}".getBytes(StandardCharsets.UTF_8));
        String payload = url.encodeToString(("{\"exp\":" + exp + "}").getBytes(StandardCharsets.UTF_8));
        return header + "." + payload + ".sig";
    }
}
