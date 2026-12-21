package cn.com.css.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 租户隔离集成测试（T11-12）：真实 MySQL + 完整过滤链。
 *
 * <p>覆盖：业务数据按租户隔离、平台管理员切换租户、无切换权限用户伪造租户头被忽略、
 * 参数与字典回落默认租户、停用租户拒绝切换。
 */
@SpringBootTest(properties = {
        AbstractIntegrationTest.DS_URL,
        AbstractIntegrationTest.DS_USER,
        AbstractIntegrationTest.DS_PASSWORD,
        AbstractIntegrationTest.DS_LOG
})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class TenantIsolationIT extends AbstractIntegrationTest {

    private static final String TENANT_HEADER = "X-Tenant-Id";

    @Test
    @DisplayName("租户隔离：业务数据互不可见、参数与字典回落默认租户、伪造租户头被忽略")
    void shouldIsolateTenantData() throws Exception {
        String adminToken = login();
        String suffix = String.valueOf(System.currentTimeMillis());
        String defaultCode = "IT-T1-" + suffix;
        String tenantCode = "IT-T2-" + suffix;
        Long tenantId = null;
        try {
            tenantId = createTenant(adminToken, "IT_T_" + suffix);
            jdbcTemplate.update("insert into biz_project(project_code, project_name, tenant_id) values(?,?,1)",
                    defaultCode, "默认租户项目");
            jdbcTemplate.update("insert into biz_project(project_code, project_name, tenant_id) values(?,?,?)",
                    tenantCode, "租户二项目", tenantId);

            // 1. 默认租户只能看到自己的项目
            List<String> defaultCodes = projectCodes(adminToken, null, suffix);
            assertThat(defaultCodes).contains(defaultCode).doesNotContain(tenantCode);

            // 2. 平台管理员切换租户后只能看到目标租户的项目
            List<String> tenantCodes = projectCodes(adminToken, String.valueOf(tenantId), suffix);
            assertThat(tenantCodes).contains(tenantCode).doesNotContain(defaultCode);

            // 3. 无 system:tenant:switch 权限的用户伪造租户头仍按本租户执行
            String bizToken = loginAs("bizuser");
            List<String> forged = projectCodes(bizToken, String.valueOf(tenantId), suffix);
            assertThat(forged).contains(defaultCode).doesNotContain(tenantCode);

            // 4. 参数：未覆盖时回落默认租户，覆盖后仅当前租户生效，恢复默认后再次回落
            assertParamFallback(adminToken, String.valueOf(tenantId));

            // 5. 字典：租户未维护字典时回落默认租户，页面枚举不出现空白
            JsonNode dicts = getDataWithTenant("/api/system/dicts/batch?codes=param_type",
                    adminToken, String.valueOf(tenantId));
            assertThat(dicts.path("param_type").size()).isGreaterThan(0);

            // 6. 停用租户后拒绝切换
            mockMvc.perform(put("/api/system/tenants/" + tenantId + "/status")
                            .param("status", "0")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/projects?pageNum=1&pageSize=10&keyword=" + suffix)
                            .header("Authorization", "Bearer " + adminToken)
                            .header(TENANT_HEADER, String.valueOf(tenantId)))
                    .andExpect(status().isForbidden());
        } finally {
            jdbcTemplate.update("delete from biz_project where project_code in (?,?)", defaultCode, tenantCode);
            if (tenantId != null) {
                jdbcTemplate.update("delete from sys_param where tenant_id = ?", tenantId);
                jdbcTemplate.update("delete from sys_tenant where id = ?", tenantId);
            }
        }
    }

    private void assertParamFallback(String token, String tenantId) throws Exception {
        String key = "resource.queue.enabled";
        JsonNode defaultRow = findParam(getData("/api/system/params", token), key);
        assertThat(defaultRow.path("paramValue").asText()).isEqualTo("true");
        long defaultId = defaultRow.path("id").asLong();

        mockMvc.perform(put("/api/system/params/" + defaultId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paramValue\":\"false\"}")
                        .header("Authorization", "Bearer " + token)
                        .header(TENANT_HEADER, tenantId))
                .andExpect(status().isOk());

        JsonNode overridden = findParam(getDataWithTenant("/api/system/params", token, tenantId), key);
        assertThat(overridden.path("paramValue").asText()).isEqualTo("false");
        assertThat(overridden.path("id").asLong()).isNotEqualTo(defaultId);

        // 默认租户不受租户覆盖影响
        assertThat(findParam(getData("/api/system/params", token), key).path("paramValue").asText())
                .isEqualTo("true");

        mockMvc.perform(put("/api/system/params/" + overridden.path("id").asLong() + "/reset")
                        .header("Authorization", "Bearer " + token)
                        .header(TENANT_HEADER, tenantId))
                .andExpect(status().isOk());
        assertThat(findParam(getDataWithTenant("/api/system/params", token, tenantId), key)
                .path("paramValue").asText()).isEqualTo("true");
    }

    private JsonNode findParam(JsonNode params, String key) {
        for (JsonNode param : params) {
            if (key.equals(param.path("paramKey").asText())) {
                return param;
            }
        }
        throw new AssertionError("参数未返回：" + key);
    }

    private Long createTenant(String token, String code) throws Exception {        MvcResult result = mockMvc.perform(post("/api/system/tenants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantCode\":\"" + code + "\",\"tenantName\":\"集成测试租户\",\"status\":1}")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        long id = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").asLong();
        assertThat(id).isPositive();
        return id;
    }

    private List<String> projectCodes(String token, String tenantId, String keyword) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/projects")
                        .param("pageNum", "1")
                        .param("pageSize", "50")
                        .param("keyword", keyword)
                        .header("Authorization", "Bearer " + token)
                        .header(TENANT_HEADER, tenantId == null ? "" : tenantId))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data");
        List<String> codes = new ArrayList<>();
        data.path("records").forEach(row -> codes.add(row.path("projectCode").asText()));
        return codes;
    }

    private String loginAs(String username) throws Exception {
        disableCaptcha();
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"Admin@123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").path("token").asText();
        assertThat(token).isNotBlank();
        return token;
    }

    private JsonNode getDataWithTenant(String url, String token, String tenantId) throws Exception {
        MvcResult result = mockMvc.perform(get(url)
                        .header("Authorization", "Bearer " + token)
                        .header(TENANT_HEADER, tenantId))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
    }
}
