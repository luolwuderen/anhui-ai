package cn.com.css.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T11-03 提示词迭代集成回归：内置纳管版本、草稿发布与归档、审计留痕、只读角色权限、
 * 未接入模型时的对比拒绝。用例结束后删除本次创建的版本并还原内置版本生效状态，保证可重复执行。
 */
@SpringBootTest(properties = {AbstractIntegrationTest.DS_URL, AbstractIntegrationTest.DS_USER,
        AbstractIntegrationTest.DS_PASSWORD, AbstractIntegrationTest.DS_LOG})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class AiPromptIntegrationTest extends AbstractIntegrationTest {

    private static final String MODULE = "提示词迭代";

    private final List<Long> promptIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long id : promptIds) {
            jdbcTemplate.update("DELETE FROM biz_ai_prompt WHERE id=?", id);
        }
        promptIds.clear();
        jdbcTemplate.update("UPDATE biz_ai_prompt SET status='PUBLISHED', publish_time=IFNULL(publish_time, NOW()) "
                + "WHERE builtin=1 AND scene='QA' AND variant='DEFAULT' AND version=1");
        jdbcTemplate.update("UPDATE sys_security_policy SET captcha_enabled=1 WHERE current_flag=1");
    }

    @Test
    @DisplayName("未登录访问提示词迭代接口返回 401")
    void shouldRejectAnonymous() throws Exception {
        mockMvc.perform(get("/api/ai/prompts"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/ai/prompts/ab/history"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/ai/prompts"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/ai/prompts/ab/run"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("内置纳管版本可查看，未纳管场景拒绝，菜单可见")
    void shouldExposeBuiltinPrompts() throws Exception {
        String token = login();

        JsonNode prompts = getData("/api/ai/prompts", token);
        assertThat(prompts.isArray()).isTrue();
        Set<String> units = new HashSet<>();
        String builtinTemplate = null;
        for (JsonNode item : prompts) {
            units.add(item.path("scene").asText() + "/" + item.path("variant").asText());
            if ("QA".equals(item.path("scene").asText()) && item.path("builtin").asBoolean()) {
                builtinTemplate = item.path("userTemplate").asText();
            }
        }
        assertThat(units).contains("QA/DEFAULT", "INDICATOR/SINGLE", "INDICATOR/BATCH", "RULE/DEFAULT");
        assertThat(builtinTemplate).contains("{{query}}").contains("{{context}}");

        JsonNode indicator = getData("/api/ai/prompts?scene=INDICATOR", token);
        assertThat(indicator.size()).isGreaterThanOrEqualTo(2);
        for (JsonNode item : indicator) {
            assertThat(item.path("scene").asText()).isEqualTo("INDICATOR");
            assertThat(item.path("variant").asText()).isIn("SINGLE", "BATCH");
            assertThat(item.path("variables").asText()).contains("context");
        }

        JsonNode unsupported = getBody("/api/ai/prompts?scene=REPORT", token);
        assertThat(unsupported.path("code").asInt()).isNotZero();
        assertThat(unsupported.path("message").asText()).contains("提示词场景未纳管");

        assertThat(menuPaths(getData("/api/auth/menus", token))).contains("/ai/prompt-iteration");
    }

    @Test
    @DisplayName("新建草稿可改可发布，发布归档旧版本并写审计留痕")
    void shouldManagePromptVersionAndWriteAudit() throws Exception {
        String token = login();

        int createBefore = count("sys_audit_log", "module=? AND action=?", MODULE, "新增提示词草稿");
        JsonNode created = postData("/api/ai/prompts", token,
                draftBody("QA 调优版：先核对依据再回答", "资料片段：{{context}}\n问题：{{query}}"));
        long id = created.path("id").asLong();
        promptIds.add(id);
        assertThat(id).isPositive();
        assertThat(created.path("status").asText()).isEqualTo("DRAFT");
        assertThat(created.path("effective").asBoolean()).isFalse();
        assertThat(created.path("builtin").asBoolean()).isFalse();
        assertThat(created.path("version").asInt()).isGreaterThanOrEqualTo(2);
        assertThat(created.path("variables").asText()).isEqualTo("query,context");
        assertThat(count("sys_audit_log", "module=? AND action=?", MODULE, "新增提示词草稿"))
                .isEqualTo(createBefore + 1);

        int updateBefore = count("sys_audit_log", "module=? AND action=?", MODULE, "修改提示词草稿");
        JsonNode updated = putData("/api/ai/prompts/" + id, token,
                draftBody("QA 调优版二：依据不足时明确拒答", "资料片段：{{context}}\n问题：{{query}}"));
        assertThat(updated.path("systemPrompt").asText()).contains("明确拒答");
        assertThat(updated.path("status").asText()).isEqualTo("DRAFT");
        assertThat(count("sys_audit_log", "module=? AND action=?", MODULE, "修改提示词草稿"))
                .isEqualTo(updateBefore + 1);

        int publishBefore = count("sys_audit_log", "module=? AND action=?", MODULE, "发布提示词版本");
        JsonNode published = postData("/api/ai/prompts/" + id + "/publish", token, "{}");
        assertThat(published.path("effective").asBoolean()).isTrue();
        assertThat(published.path("status").asText()).isEqualTo("PUBLISHED");
        assertThat(published.path("publishTime").isNull()).isFalse();
        assertThat(count("sys_audit_log", "module=? AND action=?", MODULE, "发布提示词版本"))
                .isEqualTo(publishBefore + 1);

        JsonNode qa = getData("/api/ai/prompts?scene=QA", token);
        int publishedCount = 0;
        JsonNode builtin = null;
        JsonNode mine = null;
        for (JsonNode item : qa) {
            if ("PUBLISHED".equals(item.path("status").asText())) {
                publishedCount++;
            }
            if (item.path("id").asLong() == id) {
                mine = item;
            } else if (item.path("builtin").asBoolean() && item.path("version").asInt() == 1) {
                builtin = item;
            }
        }
        assertThat(publishedCount).isEqualTo(1);
        assertThat(mine).isNotNull();
        assertThat(mine.path("effective").asBoolean()).isTrue();
        assertThat(builtin).isNotNull();
        assertThat(builtin.path("status").asText()).isEqualTo("ARCHIVED");

        JsonNode rejectDelete = deleteBody("/api/ai/prompts/" + id, token);
        assertThat(rejectDelete.path("code").asInt()).isNotZero();
        assertThat(rejectDelete.path("message").asText()).contains("仅草稿版本可删除");

        long draftId = postData("/api/ai/prompts", token,
                draftBody("待删草稿", "{{query}}{{context}}")).path("id").asLong();
        promptIds.add(draftId);
        int deleteBefore = count("sys_audit_log", "module=? AND action=?", MODULE, "删除提示词草稿");
        deleteData("/api/ai/prompts/" + draftId, token);
        assertThat(count("biz_ai_prompt", "id=?", draftId)).isZero();
        assertThat(count("sys_audit_log", "module=? AND action=?", MODULE, "删除提示词草稿"))
                .isEqualTo(deleteBefore + 1);
    }

    @Test
    @DisplayName("只读角色可查看不可维护")
    void shouldEnforceReadOnlyRole() throws Exception {
        String token = login("auditadmin");

        assertThat(getData("/api/ai/prompts", token).isArray()).isTrue();
        assertThat(menuPaths(getData("/api/auth/menus", token))).contains("/ai/prompt-iteration");

        int status = mockMvc.perform(post("/api/ai/prompts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(draftBody("越权草稿", "{{query}}{{context}}")))
                .andReturn().getResponse().getStatus();
        assertThat(status).isEqualTo(403);
    }

    @Test
    @DisplayName("未接入模型通道时提示词对比明确报错，不落批次")
    void shouldRefuseAbRunWithoutModel() throws Exception {
        String token = login();
        JsonNode qa = getData("/api/ai/prompts?scene=QA", token);
        Long promptId = null;
        for (JsonNode item : qa) {
            if (item.path("builtin").asBoolean()) {
                promptId = item.path("id").asLong();
                break;
            }
        }
        assertThat(promptId).isNotNull();

        int abBefore = count("biz_ai_prompt_ab", "ab_no LIKE 'AB-%'");
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("query", "专项债券资金能否用于经常性支出");
        input.put("context", "专项债券资金应当用于有一定收益的公益性项目");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("mode", "TRIAL");
        body.put("scene", "QA");
        body.put("variant", "DEFAULT");
        body.put("basePromptId", promptId);
        body.put("baseThinking", false);
        body.put("targetPromptId", promptId);
        body.put("targetThinking", true);
        body.put("input", input);

        JsonNode result = postBody("/api/ai/prompts/ab/run", token, objectMapper.writeValueAsString(body));

        assertThat(result.path("code").asInt()).isNotZero();
        assertThat(result.path("message").asText()).contains("未接入模型通道");
        assertThat(count("biz_ai_prompt_ab", "ab_no LIKE 'AB-%'")).isEqualTo(abBefore);
    }

    private String draftBody(String systemPrompt, String userTemplate) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("scene", "QA");
        body.put("variant", "DEFAULT");
        body.put("systemPrompt", systemPrompt);
        body.put("userTemplate", userTemplate);
        body.put("remark", "集成回归临时版本");
        return objectMapper.writeValueAsString(body);
    }

    private String login(String username) throws Exception {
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

    private JsonNode getBody(String url, String token) throws Exception {
        MvcResult result = mockMvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode postBody(String url, String token, String body) throws Exception {
        MvcResult result = mockMvc.perform(post(url)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode deleteBody(String url, String token) throws Exception {
        MvcResult result = mockMvc.perform(delete(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private void deleteData(String url, String token) throws Exception {
        JsonNode body = deleteBody(url, token);
        assertThat(body.path("code").asInt()).isZero();
    }

    private List<String> menuPaths(JsonNode node) {
        List<String> paths = new ArrayList<>();
        collectPaths(node, paths);
        return paths;
    }

    private void collectPaths(JsonNode node, List<String> paths) {
        if (node == null || node.isNull()) {
            return;
        }
        if (node.isArray()) {
            node.forEach(child -> collectPaths(child, paths));
            return;
        }
        if (node.hasNonNull("path")) {
            paths.add(node.path("path").asText());
        }
        if (node.has("children")) {
            collectPaths(node.path("children"), paths);
        }
    }
}
