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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 工作流 DSL 集成测试：真实 MySQL + V41 迁移，验证列表、校验、条件分支与并行执行。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=${IT_DB_URL:jdbc:mysql://127.0.0.1:3307/debt_audit_it?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true}",
        "spring.datasource.username=${IT_DB_USER:root}",
        "spring.datasource.password=${IT_DB_PASSWORD:123456}",
        "logging.level.cn.com.css=warn"
})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class WorkflowDslIntegrationTest {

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
    @DisplayName("工作流列表、DSL 校验、标准流程执行与条件分支路由")
    void shouldValidateAndRunWorkflow() throws Exception {
        String token = login();

        JsonNode workflows = getData("/api/workflows", token);
        assertThat(workflows.isArray()).isTrue();
        assertThat(workflows.size()).isGreaterThanOrEqualTo(3);

        long standardId = findId(workflows, "标准审核流程");
        JsonNode validation = getData("/api/workflows/" + standardId + "/validate", token);
        assertThat(validation.path("valid").asBoolean()).isTrue();
        assertThat(validation.path("nodeCount").asInt()).isEqualTo(11);

        JsonNode run = postData("/api/workflows/" + standardId + "/run", token,
                "{\"input\":{\"projectId\":123}}");
        assertThat(run.path("status").asText()).isEqualTo("SUCCESS");
        assertThat(run.path("trace").size()).isEqualTo(11);
        // 回输节点输出结构化结论与报告请求标记，报告文件由报告模块生成
        assertThat(run.path("output").path("reportEnabled").asBoolean()).isTrue();
        assertThat(run.path("output").path("reportGenerated").asBoolean()).isFalse();

        long condId = findId(workflows, "专项债券发行材料智能审核流程");
        JsonNode matched = postData("/api/workflows/" + condId + "/run", token,
                "{\"input\":{\"indicatorComplete\":true}}");
        assertThat(matched.path("status").asText()).isEqualTo("SUCCESS");
        assertThat(traceStatus(matched, "z4")).isEqualTo("SUCCESS");
        assertThat(traceStatus(matched, "z5")).isEqualTo("SUCCESS");
        assertThat(traceStatus(matched, "z6")).isEqualTo("SUCCESS");

        JsonNode unmatched = postData("/api/workflows/" + condId + "/run", token,
                "{\"input\":{\"indicatorComplete\":false}}");
        assertThat(unmatched.path("status").asText()).isEqualTo("SUCCESS");
        assertThat(traceStatus(unmatched, "z4")).isEqualTo("SUCCESS");
        assertThat(traceStatus(unmatched, "z5")).isEqualTo("SKIPPED");

        JsonNode debugNode = postData("/api/workflows/" + standardId + "/debug/node", token,
                "{\"nodeId\":\"n1\",\"input\":{\"projectId\":123}}");
        assertThat(debugNode.path("trace").path("status").asText()).isEqualTo("SUCCESS");
        assertThat(debugNode.path("output").path("projectFound").asBoolean()).isFalse();
        assertThat(debugNode.path("output").path("fileCount").asInt()).isZero();
        assertThat(debugNode.path("trace").path("logs").size()).isGreaterThan(0);

        JsonNode paused = postData("/api/workflows/" + standardId + "/debug/run", token,
                "{\"input\":{\"projectId\":123},\"breakpoints\":[\"n2\"]}");
        assertThat(paused.path("status").asText()).isEqualTo("PAUSED");
        assertThat(paused.path("paused").asBoolean()).isTrue();
        assertThat(paused.path("pendingNodeId").asText()).isEqualTo("n2");
        assertThat(paused.path("trace").size()).isEqualTo(1);

        JsonNode resumed = postData("/api/workflows/" + standardId + "/debug/resume", token,
                "{\"runId\":" + paused.path("id").asLong() + "}");
        assertThat(resumed.path("status").asText()).isEqualTo("SUCCESS");
        assertThat(resumed.path("paused").asBoolean()).isFalse();
        assertThat(resumed.path("trace").size()).isEqualTo(11);

        JsonNode invalid = postData("/api/workflows/validate", token,
                "{\"name\":\"非法流程\",\"failStrategy\":\"ABORT\",\"nodes\":[],\"edges\":[]}");
        assertThat(invalid.path("valid").asBoolean()).isFalse();
        assertThat(issueCodes(invalid)).contains("DSL_NODES_EMPTY");
    }

    private long findId(JsonNode workflows, String name) {
        for (JsonNode item : workflows) {
            if (name.equals(item.path("name").asText())) {
                return item.path("id").asLong();
            }
        }
        throw new AssertionError("未找到流程：" + name);
    }

    private String traceStatus(JsonNode run, String nodeId) {
        for (JsonNode trace : run.path("trace")) {
            if (nodeId.equals(trace.path("nodeId").asText())) {
                return trace.path("status").asText();
            }
        }
        return null;
    }

    private List<String> issueCodes(JsonNode validation) {
        List<String> codes = new ArrayList<>();
        validation.path("issues").forEach(issue -> codes.add(issue.path("code").asText()));
        return codes;
    }

    private JsonNode getData(String url, String token) throws Exception {
        MvcResult result = mockMvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
    }

    private JsonNode postData(String url, String token, String body) throws Exception {
        MvcResult result = mockMvc.perform(post(url)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
    }

    private String login() throws Exception {
        disableCaptcha();
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"Admin@123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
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
}
