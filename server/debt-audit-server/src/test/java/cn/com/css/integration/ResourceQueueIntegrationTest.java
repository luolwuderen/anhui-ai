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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T11-06 队列与资源隔离集成回归：队列统计接口、参数运行时生效、匿名与越权拒绝、迁移种子。
 * 用例结束还原参数与验证码开关，保证可重复执行。
 */
@SpringBootTest(properties = {AbstractIntegrationTest.DS_URL, AbstractIntegrationTest.DS_USER,
        AbstractIntegrationTest.DS_PASSWORD, AbstractIntegrationTest.DS_LOG})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class ResourceQueueIntegrationTest extends AbstractIntegrationTest {

    @AfterEach
    void cleanup() {
        jdbcTemplate.update("UPDATE sys_param SET param_value = default_value WHERE param_key LIKE 'resource.queue.%'");
        jdbcTemplate.update("UPDATE sys_security_policy SET captcha_enabled = 1 WHERE current_flag = 1");
    }

    @Test
    @DisplayName("未登录访问资源队列状态返回 401")
    void shouldRejectAnonymous() throws Exception {
        mockMvc.perform(get("/api/ai/usage/queues")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("三类队列默认参数就位，修改参数后统计即时生效")
    void shouldExposeQueuesAndApplyRuntimeParam() throws Exception {
        String token = login();
        assertThat(count("sys_param", "param_key LIKE 'resource.queue.%'")).isEqualTo(8);

        JsonNode queues = getData("/api/ai/usage/queues", token);
        assertThat(queues.size()).isEqualTo(3);
        assertThat(queues.get(0).path("type").asText()).isEqualTo("PARSE");
        assertThat(queues.get(0).path("typeName").asText()).isEqualTo("解析");
        assertThat(queues.get(0).path("concurrency").asInt()).isEqualTo(2);
        assertThat(queues.get(0).path("capacity").asInt()).isEqualTo(20);
        assertThat(queues.get(1).path("type").asText()).isEqualTo("MODEL");
        assertThat(queues.get(1).path("concurrency").asInt()).isEqualTo(10);
        assertThat(queues.get(2).path("type").asText()).isEqualTo("RULE");
        assertThat(queues.get(2).path("concurrency").asInt()).isEqualTo(4);

        jdbcTemplate.update("UPDATE sys_param SET param_value = '5' "
                + "WHERE param_key = 'resource.queue.model.concurrency'");
        JsonNode changed = getData("/api/ai/usage/queues", token);
        assertThat(changed.get(1).path("concurrency").asInt()).isEqualTo(5);
    }

    @Test
    @DisplayName("业务角色无用量看板权限，禁止查看队列状态")
    void shouldRejectBizUser() throws Exception {
        String token = login("bizuser");
        assertThat(mockMvc.perform(get("/api/ai/usage/queues")
                        .header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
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
}
