package cn.com.css.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T11-13 开放接口集成回归：令牌换取与鉴权、租户隔离、限流 429、停用拒绝、写接口幂等与接口文档。
 *
 * <p>用例自建开放应用（app_name 以 IT- 开头），结束后清理应用、幂等记录、调用日志与测试任务，保证可重复执行。
 */
@SpringBootTest(properties = {AbstractIntegrationTest.DS_URL, AbstractIntegrationTest.DS_USER,
        AbstractIntegrationTest.DS_PASSWORD, AbstractIntegrationTest.DS_LOG})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class OpenApiIT extends AbstractIntegrationTest {

    private static final String APP_NAME = "IT-开放应用";
    private static final String TASK_NAME = "IT-开放接口任务";
    private static final long OTHER_TENANT_ID = 9901L;

    private String adminToken;
    private long appId;
    private String appKey;
    private String appSecret;

    public static boolean dbAvailable() {
        return AbstractIntegrationTest.dbAvailable();
    }

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login();
        cleanup();
        JsonNode created = postData("/api/system/open-apps", adminToken,
                "{\"appName\":\"" + APP_NAME + "\",\"tenantId\":1,\"rateLimitQps\":100}");
        appId = created.path("id").asLong();
        appKey = created.path("appKey").asText();
        appSecret = created.path("appSecret").asText();
        assertThat(appId).isPositive();
        assertThat(appKey).startsWith("ak");
        assertThat(appSecret).hasSize(48);
    }

    @AfterEach
    void tearDown() {
        cleanup();
    }

    @Test
    @DisplayName("无令牌调用开放接口返回 401，错误密钥换取令牌同样 401")
    void shouldRejectAnonymousAndBadSecret() throws Exception {
        mockMvc.perform(get("/api/open/v1/projects"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/open/v1/projects").header("Authorization", "Bearer bad-token"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/open/v1/auth/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appKey\":\"" + appKey + "\",\"appSecret\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("换取令牌后可查询本租户项目，且响应不含其他租户数据")
    void shouldQueryProjectsWithinTenant() throws Exception {
        long otherProjectId = createOtherTenantProject();
        String token = openToken();

        MvcResult result = mockMvc.perform(get("/api/open/v1/projects?pageSize=200")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data");
        assertThat(data.path("total").asInt()).isPositive();
        data.path("records").forEach(row ->
                assertThat(row.path("projectCode").asText()).isNotEqualTo("IT-OTHER-T1"));
        // 其他租户的项目详情按不可见处理（业务错误码，不泄露存在性）
        MvcResult detail = mockMvc.perform(get("/api/open/v1/projects/" + otherProjectId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode detailBody = objectMapper.readTree(detail.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(detailBody.path("code").asInt()).isNotZero();
    }

    @Test
    @DisplayName("超过限流额度返回 429 并带 Retry-After")
    void shouldReturn429WhenOverQuota() throws Exception {
        jdbcTemplate.update("UPDATE sys_open_app SET rate_limit_qps = 1 WHERE id = ?", appId);
        String token = openToken();

        mockMvc.perform(get("/api/open/v1/dicts/task_exec_status")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        MvcResult limited = mockMvc.perform(get("/api/open/v1/dicts/task_exec_status")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isTooManyRequests())
                .andReturn();
        assertThat(limited.getResponse().getHeader("Retry-After")).isNotBlank();
    }

    @Test
    @DisplayName("停用应用后已签发令牌立即失效")
    void shouldRejectDisabledApp() throws Exception {
        String token = openToken();
        mockMvc.perform(get("/api/open/v1/projects").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/system/open-apps/" + appId + "/status")
                        .param("status", "0")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/open/v1/projects").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("创建审核任务：requestId 幂等，重复提交返回首次任务")
    void shouldCreateTaskIdempotently() throws Exception {
        Long projectId = jdbcTemplate.queryForObject(
                "SELECT id FROM biz_project WHERE tenant_id = 1 AND status = 1 ORDER BY id LIMIT 1", Long.class);
        assertThat(projectId).isNotNull();
        String token = openToken();
        String body = "{\"name\":\"" + TASK_NAME + "\",\"projectIds\":[" + projectId
                + "],\"requestId\":\"it-req-1\"}";

        JsonNode first = postOpen("/api/open/v1/audit-tasks", token, body);
        assertThat(first.path("taskId").asLong()).isPositive();
        assertThat(first.path("duplicated").asBoolean()).isFalse();

        JsonNode second = postOpen("/api/open/v1/audit-tasks", token, body);
        assertThat(second.path("taskId").asLong()).isEqualTo(first.path("taskId").asLong());
        assertThat(second.path("duplicated").asBoolean()).isTrue();

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM biz_task WHERE name = ?", Integer.class, TASK_NAME);
        assertThat(count).isEqualTo(1);

        // 任务状态接口可读取刚创建的任务
        JsonNode taskStatus = getOpen("/api/open/v1/tasks/" + first.path("taskId").asLong() + "/status", token);
        assertThat(taskStatus.path("publishStatus").asText()).isEqualTo("DRAFT");
    }

    @Test
    @DisplayName("创建或修改应用时拒绝绑定已停用租户")
    void shouldRejectDisabledTenant() throws Exception {
        jdbcTemplate.update("INSERT INTO sys_tenant (id, tenant_code, tenant_name, status) "
                + "VALUES (9902, 'IT_DISABLED', 'IT 停用租户', 0)");
        MvcResult result = mockMvc.perform(post("/api/system/open-apps")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appName\":\"IT-停用租户应用\",\"tenantId\":9902}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(body.path("code").asInt()).isNotZero();
        assertThat(body.path("message").asText()).contains("停用");
        assertThat(count("sys_open_app", "app_name = ?", "IT-停用租户应用")).isZero();

        MvcResult updated = mockMvc.perform(put("/api/system/open-apps/" + appId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appName\":\"" + APP_NAME + "\",\"tenantId\":9902}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode updateBody = objectMapper.readTree(updated.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(updateBody.path("code").asInt()).isNotZero();
        assertThat(updateBody.path("message").asText()).contains("停用");
        Long tenantId = jdbcTemplate.queryForObject(
                "SELECT tenant_id FROM sys_open_app WHERE id = ?", Long.class, appId);
        assertThat(tenantId).isEqualTo(1L);
    }

    @Test
    @DisplayName("接口文档可访问，开放接口分组包含开放接口路径")
    void shouldExposeOpenApiDocs() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs/open-api"))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).contains("/api/open/v1/projects").contains("/api/open/v1/auth/token");
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    private String openToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/open/v1/auth/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appKey\":\"" + appKey + "\",\"appSecret\":\"" + appSecret + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").path("accessToken").asText();
        assertThat(token).isNotBlank();
        return token;
    }

    private JsonNode postOpen(String url, String token, String body) throws Exception {
        MvcResult result = mockMvc.perform(post(url)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(node.path("code").asInt()).isZero();
        return node.path("data");
    }

    private JsonNode getOpen(String url, String token) throws Exception {
        MvcResult result = mockMvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(node.path("code").asInt()).isZero();
        return node.path("data");
    }

    /** 造一条其他租户的项目，用于验证跨租户不可见。 */
    private long createOtherTenantProject() {
        jdbcTemplate.update("INSERT IGNORE INTO sys_tenant (id, tenant_code, tenant_name, status) "
                + "VALUES (?, 'IT_T2', 'IT 第二租户', 1)", OTHER_TENANT_ID);
        jdbcTemplate.update("INSERT INTO biz_project (tenant_id, project_code, project_name, region, batch, unit, "
                        + "project_type, fund_field, apply_amount, material_completeness, status) "
                        + "VALUES (?, 'IT-OTHER-T1', 'IT 其他租户项目', '测试区', 'IT 批次', 'IT 单位', "
                        + "'在建', '市政', 1000, 10, 1)",
                OTHER_TENANT_ID);
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM biz_project WHERE tenant_id = ? AND project_code = 'IT-OTHER-T1'",
                Long.class, OTHER_TENANT_ID);
        assertThat(id).isNotNull();
        return id;
    }

    private void cleanup() {
        List<String> keys = jdbcTemplate.queryForList(
                "SELECT app_key FROM sys_open_app WHERE app_name LIKE 'IT-%'", String.class);
        for (String key : keys) {
            jdbcTemplate.update("DELETE FROM sys_open_idempotent WHERE app_key = ?", key);
            jdbcTemplate.update("DELETE FROM sys_open_api_log WHERE app_key = ?", key);
        }
        jdbcTemplate.update("DELETE FROM sys_open_app WHERE app_name LIKE 'IT-%'");
        jdbcTemplate.update("DELETE FROM biz_task_project WHERE task_id IN "
                + "(SELECT id FROM biz_task WHERE name LIKE 'IT-%')");
        jdbcTemplate.update("DELETE FROM biz_task WHERE name LIKE 'IT-%'");
        jdbcTemplate.update("DELETE FROM biz_project WHERE project_code = 'IT-OTHER-T1'");
        jdbcTemplate.update("DELETE FROM sys_tenant WHERE tenant_code IN ('IT_T2', 'IT_DISABLED')");
    }
}
