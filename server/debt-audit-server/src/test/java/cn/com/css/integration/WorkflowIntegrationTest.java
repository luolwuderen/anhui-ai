package cn.com.css.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 端到端集成冒烟测试：真实 MySQL + Flyway 迁移，覆盖登录 → 任务创建/发布 → 异步执行 → 人工复核。
 * 依赖本地 3307 端口 MySQL，不可用时自动跳过（不阻塞无数据库环境）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=${IT_DB_URL:jdbc:mysql://127.0.0.1:3307/debt_audit_it?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true}",
        "spring.datasource.username=${IT_DB_USER:root}",
        "spring.datasource.password=${IT_DB_PASSWORD:123456}",
        "logging.level.cn.com.css=warn"
})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class WorkflowIntegrationTest {

    private static final String BASE_URL = System.getenv().getOrDefault("IT_DB_BASE", "jdbc:mysql://127.0.0.1:3307/");
    private static final String DB_USER = System.getenv().getOrDefault("IT_DB_USER", "root");
    private static final String DB_PASSWORD = System.getenv().getOrDefault("IT_DB_PASSWORD", "123456");
    private static boolean available;

    static {
        try (Connection connection = DriverManager.getConnection(
                BASE_URL + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
                DB_USER, DB_PASSWORD)) {
            connection.createStatement().execute(
                    "CREATE DATABASE IF NOT EXISTS debt_audit_it DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci");
            available = true;
        } catch (Exception exception) {
            available = false;
        }
    }

    static boolean dbAvailable() {
        return available;
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("登录后创建并发布任务，异步执行完成后可提交人工复核")
    void shouldCompleteTaskExecutionAndReviewFlow() throws Exception {
        String token = login();
        List<Long> projectIds = projectIds(token);
        assertThat(projectIds).hasSizeGreaterThanOrEqualTo(2);

        long taskId = createTask(token, projectIds.subList(0, 2));
        mockMvc.perform(put("/api/tasks/{id}/publish", taskId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        MvcResult execResult = mockMvc.perform(post("/api/task-runs/tasks/{id}/execute", taskId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        long runId = objectMapper.readTree(execResult.getResponse().getContentAsString()).path("data").asLong();
        assertThat(runId).isGreaterThan(0);

        awaitRunFinished(token, taskId);

        JsonNode reviewProjects = getJson("/api/reviews/projects?runId=" + runId + "&pageNum=1&pageSize=10", token)
                .path("data").path("records");
        assertThat(reviewProjects.size()).isGreaterThan(0);
        List<Long> runProjectIds = new ArrayList<>();
        reviewProjects.forEach(item -> runProjectIds.add(item.path("runProjectId").asLong()));
        assertThat(runProjectIds).doesNotContainNull();

        String batchBody = objectMapper.writeValueAsString(java.util.Map.of(
                "opinion", "集成测试一键复核",
                "items", runProjectIds.stream().map(id -> java.util.Map.of(
                        "runProjectId", id, "result", "PASS", "opinion", "集成测试复核通过")).toList()));
        MvcResult batchResult = mockMvc.perform(post("/api/reviews/batch")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batchBody))
                .andExpect(status().isOk())
                .andReturn();
        int reviewed = objectMapper.readTree(batchResult.getResponse().getContentAsString()).path("data").asInt();
        assertThat(reviewed).isGreaterThan(0);
    }

    private String login() throws Exception {
        disableCaptcha();
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"Admin@123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
        assertThat(token).isNotBlank();
        return token;
    }

    private void disableCaptcha() throws Exception {
        try (Connection connection = DriverManager.getConnection(
                BASE_URL + "debt_audit_it?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
                DB_USER, DB_PASSWORD);
             var statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE sys_security_policy SET captcha_enabled = 0 WHERE current_flag = 1");
        }
    }

    private List<Long> projectIds(String token) throws Exception {
        JsonNode records = getJson("/api/projects?pageNum=1&pageSize=5", token)
                .path("data").path("records");
        List<Long> ids = new ArrayList<>();
        records.forEach(item -> ids.add(item.path("id").asLong()));
        return ids;
    }

    private long createTask(String token, List<Long> projectIds) throws Exception {
        String body = objectMapper.writeValueAsString(java.util.Map.of(
                "name", "集成测试任务-" + System.currentTimeMillis(),
                "batch", "集成测试批次",
                "execMode", "MANUAL",
                "projectIds", projectIds,
                "remark", "集成测试自动创建"));
        MvcResult result = mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        long taskId = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").asLong();
        assertThat(taskId).isGreaterThan(0);
        return taskId;
    }

    private void awaitRunFinished(String token, long taskId) throws Exception {
        long deadline = System.currentTimeMillis() + 30_000;
        while (System.currentTimeMillis() < deadline) {
            JsonNode data = getJson("/api/task-runs/tasks/" + taskId, token).path("data");
            String runStatus = data.path("runStatus").asText();
            String execStatus = data.path("execStatus").asText();
            if ("COMPLETED".equals(runStatus) && "COMPLETED".equals(execStatus)) {
                return;
            }
            assertThat(runStatus).isNotEqualTo("INTERRUPTED");
            Thread.sleep(300);
        }
        throw new AssertionError("任务执行超时未完成: taskId=" + taskId);
    }

    private JsonNode getJson(String url, String token) throws Exception {
        MvcResult result = mockMvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
