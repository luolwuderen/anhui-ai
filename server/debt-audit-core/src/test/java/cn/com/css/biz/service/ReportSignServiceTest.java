package cn.com.css.biz.service;

import cn.com.css.biz.config.ReportPdfProperties;
import cn.com.css.biz.service.impl.ReportSignServiceImpl;
import cn.com.css.common.crypto.Sm3Util;
import cn.com.css.common.exception.BizException;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

class ReportSignServiceTest {

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("未配置签章服务时仅生成摘要留痕，不伪造流水号")
    void shouldFallbackToHashMode() {
        ReportSignService service = new ReportSignServiceImpl(new ReportPdfProperties(), new ObjectMapper());
        String sm3 = Sm3Util.hex("content");

        ReportSignService.SignResult sign = service.sign("RPT-2026-0301", sm3, "张复核",
                LocalDateTime.of(2026, 11, 12, 17, 0));

        assertThat(sign.mode()).isEqualTo(ReportSignService.MODE_HASH);
        assertThat(sign.signNo()).isNull();
        assertThat(sign.sealImage()).isNull();
        assertThat(sign.contentSm3()).isEqualTo(sm3);
    }

    @Test
    @DisplayName("配置签章服务后回传签章流水号、机构与印章图片")
    void shouldCallRemoteSignService() throws Exception {
        AtomicReference<String> received = new AtomicReference<>();
        AtomicReference<String> auth = new AtomicReference<>();
        byte[] seal = new byte[]{1, 2, 3};
        startServer(exchange -> {
            received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String body = "{\"signNo\":\"SIGN-20261112-001\",\"signOrg\":\"财政评审中心\","
                    + "\"signTime\":\"2026-11-12 17:05:00\",\"sealImage\":\""
                    + Base64.getEncoder().encodeToString(seal) + "\"}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        ReportSignService.SignResult sign = remoteService("sign-key-1").sign("RPT-2026-0301", "abc123", "张复核",
                LocalDateTime.of(2026, 11, 12, 17, 0));

        assertThat(sign.mode()).isEqualTo(ReportSignService.MODE_CA);
        assertThat(sign.signNo()).isEqualTo("SIGN-20261112-001");
        assertThat(sign.signOrg()).isEqualTo("财政评审中心");
        assertThat(sign.sealImage()).isEqualTo(seal);
        assertThat(received.get()).contains("\"reportNo\":\"RPT-2026-0301\"", "\"sm3\":\"abc123\"",
                "\"operator\":\"张复核\"");
        assertThat(auth.get()).isEqualTo("Bearer sign-key-1");
    }

    @Test
    @DisplayName("签章服务返回异常时终止终稿生成，避免未签章文件被当作已签章")
    void shouldRejectWhenSignServiceFails() throws Exception {
        startServer(exchange -> {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });

        assertThatThrownBy(() -> remoteService("").sign("RPT-2026-0301", "abc123", "张复核",
                LocalDateTime.of(2026, 11, 12, 17, 0)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("电子签章服务返回异常");
    }

    private ReportSignService remoteService(String key) {
        ReportPdfProperties properties = new ReportPdfProperties();
        properties.setSignUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/sign");
        properties.setSignKey(key);
        properties.setSignTimeoutMs(3000);
        return new ReportSignServiceImpl(properties, new ObjectMapper());
    }

    private void startServer(com.sun.net.httpserver.HttpHandler handler) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/sign", handler);
        server.start();
    }
}
