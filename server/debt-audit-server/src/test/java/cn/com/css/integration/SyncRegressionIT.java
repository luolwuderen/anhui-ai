package cn.com.css.integration;

import cn.com.css.biz.integration.IntegrationConfigProvider;
import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 形态 A-P0：数据对接回归。覆盖回传幂等、回传留痕、抽取留痕与候选池写入。
 * 使用本地 HttpServer 模拟一体化债务系统，验证真实 HTTP 链路（鉴权 NONE）。
 * 每次回传前清空 biz_sync_result，使已复核项目重新成为待回传，保证可重复。
 */
@SpringBootTest(properties = {AbstractIntegrationTest.DS_URL, AbstractIntegrationTest.DS_USER,
        AbstractIntegrationTest.DS_PASSWORD, AbstractIntegrationTest.DS_LOG})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class SyncRegressionIT extends AbstractIntegrationTest {

    private static final String IT_PROJECT_CODE = "IT-SYNC-001";
    private static final AtomicInteger PUSH_ACCEPTED = new AtomicInteger(0);
    private static HttpServer upstream;

    @Autowired
    private IntegrationConfigProvider configProvider;

    @BeforeAll
    static void startUpstream() throws Exception {
        upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        upstream.createContext("/projects/pending", exchange -> respond(exchange,
                "{\"code\":0,\"message\":\"\",\"data\":{\"items\":[{\"projectCode\":\"" + IT_PROJECT_CODE
                        + "\",\"projectName\":\"对接回归项目\",\"batch\":\"2026 年第三批次\","
                        + "\"applyAmount\":1200.00,\"updatedAt\":\"2026-12-01 08:00:00\"}],"
                        + "\"total\":1,\"hasNext\":false},\"requestId\":\"it-req-1\"}"));
        upstream.createContext("/review-results", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            int accepted = body.split("runProjectId", -1).length - 1;
            PUSH_ACCEPTED.addAndGet(accepted);
            respond(exchange, "{\"code\":0,\"message\":\"\",\"data\":{\"accepted\":" + accepted
                    + ",\"failed\":0,\"receiptNo\":\"IT-RCPT\",\"requestId\":\"it-req-2\"}}");
        });
        upstream.start();
    }

    @AfterAll
    static void stopUpstream() {
        if (upstream != null) {
            upstream.stop(0);
        }
    }

    @BeforeEach
    void prepare() {
        PUSH_ACCEPTED.set(0);
        // 清空回传结果：让 REVIEW_DONE 的轮次项目重新进入待回传集合
        jdbcTemplate.update("DELETE FROM biz_sync_result");
        jdbcTemplate.update("DELETE FROM biz_sync_result_error");
        jdbcTemplate.update("DELETE FROM biz_project_candidate WHERE project_code = ?", IT_PROJECT_CODE);
        // 指向本地模拟上游，鉴权 NONE，避免依赖密钥
        jdbcTemplate.update("INSERT INTO sys_integration "
                        + "(code, base_url, auth_type, app_key, app_secret_cipher, timeout_ms, batch_size, enabled, remark, update_time) "
                        + "VALUES ('integrated_debt', ?, 'NONE', '', '', 5000, 50, 1, 'IT 本地模拟上游', NOW()) "
                        + "ON DUPLICATE KEY UPDATE base_url = VALUES(base_url), auth_type = 'NONE', app_key = '', "
                        + "app_secret_cipher = '', timeout_ms = 5000, batch_size = 50, enabled = 1, update_time = NOW()",
                "http://127.0.0.1:" + upstream.getAddress().getPort());
        configProvider.invalidate();
    }

    @AfterEach
    void restoreConfig() {
        // 关闭对接配置，避免影响其他集成用例
        jdbcTemplate.update("UPDATE sys_integration SET enabled = 0, base_url = '' WHERE code = 'integrated_debt'");
        configProvider.invalidate();
    }

    @Test
    @DisplayName("回传评审结果幂等：同批数据第二次回传不重复写入 biz_sync_result，但仍留痕")
    void push_shouldBeIdempotentWithoutDuplicatingResults() throws Exception {
        String token = login();
        int pendingBefore = count("biz_task_run_project",
                "review_status='DONE' AND id NOT IN (SELECT run_project_id FROM biz_sync_result)");
        int resultBefore = count("biz_sync_result", "1=1");
        int logBefore = count("biz_sync_log", "direction='OUTBOUND'");

        // 第一次回传：写入全部待回传
        JsonNode first = postData("/api/sync/push", token, "");
        assertThat(first.path("direction").asText()).isEqualTo("OUTBOUND");
        assertThat(first.path("status").asText()).isEqualTo("SUCCESS");
        assertThat(first.path("successCount").asInt()).isEqualTo(pendingBefore);
        assertThat(PUSH_ACCEPTED.get()).isEqualTo(pendingBefore);
        assertThat(count("biz_sync_result", "1=1")).isEqualTo(resultBefore + pendingBefore);
        assertThat(count("biz_sync_log", "direction='OUTBOUND'")).isEqualTo(logBefore + 1);

        // 第二次回传：幂等，无新增结果，但仍写一条日志
        JsonNode second = postData("/api/sync/push", token, "");
        assertThat(second.path("successCount").asInt()).isEqualTo(0);
        assertThat(second.path("message").asText()).contains("无待回传");
        assertThat(count("biz_sync_result", "1=1")).isEqualTo(resultBefore + pendingBefore);
        assertThat(count("biz_sync_log", "direction='OUTBOUND'")).isEqualTo(logBefore + 2);
    }

    @Test
    @DisplayName("回传留痕：biz_sync_result 记录回执与推送时间，biz_sync_cursor 更新 REVIEW_RESULT 水位")
    void push_shouldLeaveTraces() throws Exception {
        String token = login();
        postData("/api/sync/push", token, "");

        Integer nullPush = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM biz_sync_result WHERE push_time IS NULL", Integer.class);
        assertThat(nullPush).isEqualTo(0);
        Integer noReceipt = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM biz_sync_result WHERE receipt_no IS NULL OR receipt_no = ''", Integer.class);
        assertThat(noReceipt).isEqualTo(0);

        assertThat(count("biz_sync_cursor", "biz_type=?", "REVIEW_RESULT")).isEqualTo(1);
        String cursorValue = jdbcTemplate.queryForObject(
                "SELECT cursor_value FROM biz_sync_cursor WHERE biz_type=?", String.class, "REVIEW_RESULT");
        assertThat(cursorValue).isNotBlank();
    }

    @Test
    @DisplayName("抽取待评审项目：真实外呼后写候选池、INBOUND 日志并更新 PROJECT_REVIEW 水位")
    void pull_shouldWriteCandidateAndCursor() throws Exception {
        String token = login();
        int logBefore = count("biz_sync_log", "direction='INBOUND'");

        JsonNode pulled = postData("/api/sync/pull", token, "");
        assertThat(pulled.path("direction").asText()).isEqualTo("INBOUND");
        assertThat(pulled.path("status").asText()).isEqualTo("SUCCESS");
        assertThat(pulled.path("successCount").asInt()).isEqualTo(1);
        assertThat(pulled.path("requestId").asText()).isEqualTo("it-req-header");

        assertThat(count("biz_project_candidate", "project_code=?", IT_PROJECT_CODE)).isEqualTo(1);
        assertThat(count("biz_sync_log", "direction='INBOUND'")).isEqualTo(logBefore + 1);
        assertThat(count("biz_sync_cursor", "biz_type=?", "PROJECT_REVIEW")).isEqualTo(1);
        String cursorValue = jdbcTemplate.queryForObject(
                "SELECT cursor_value FROM biz_sync_cursor WHERE biz_type=?", String.class, "PROJECT_REVIEW");
        assertThat(cursorValue).isEqualTo("2026-12-01 08:00:00");
    }

    private static void respond(HttpExchange exchange, String body) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.getResponseHeaders().add("X-Request-Id", "it-req-header");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
