package cn.com.css.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 集成测试基类：真实 MySQL（独立库 debt_audit_it）+ MockMvc。
 *
 * <p>子类需在类上标注：
 * <pre>
 * &#64;SpringBootTest(properties = {AbstractIntegrationTest.DS_URL, AbstractIntegrationTest.DS_PROPS})
 * &#64;AutoConfigureMockMvc
 * &#64;EnabledIf("dbAvailable")
 * </pre>
 *
 * <p>所有写操作断言均采用 before/after 相对计数或 marker 清理，保证可重复执行，
 * 不依赖 debt_audit_it 的当前数据状态。
 */
public abstract class AbstractIntegrationTest {

    protected static final String DB_BASE = System.getenv().getOrDefault("IT_DB_BASE", "jdbc:mysql://127.0.0.1:3307/");
    protected static final String DB_NAME = "debt_audit_it";
    protected static final String DB_USER = System.getenv().getOrDefault("IT_DB_USER", "root");
    protected static final String DB_PASSWORD = System.getenv().getOrDefault("IT_DB_PASSWORD", "123456");

    /** 供子类 @SpringBootTest(properties={...}) 内联引用的编译期常量（必须含完整键前缀）。 */
    protected static final String DS_URL = "spring.datasource.url=${IT_DB_URL:jdbc:mysql://127.0.0.1:3307/debt_audit_it?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true}";
    protected static final String DS_USER = "spring.datasource.username=${IT_DB_USER:root}";
    protected static final String DS_PASSWORD = "spring.datasource.password=${IT_DB_PASSWORD:123456}";
    protected static final String DS_LOG = "logging.level.cn.com.css=warn";

    private static boolean available;

    static {
        try (Connection connection = DriverManager.getConnection(
                DB_BASE + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
                DB_USER, DB_PASSWORD)) {
            connection.createStatement().execute(
                    "CREATE DATABASE IF NOT EXISTS " + DB_NAME + " DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci");
            available = true;
        } catch (Exception exception) {
            available = false;
        }
    }

    /** 无 DB 环境下通过 @EnabledIf 自动跳过，不阻断构建。 */
    public static boolean dbAvailable() {
        return available;
    }

    /** 建立到指定库的裸 JDBC 连接（dbName 传空串则连到 server 级别，用于建删库）。 */
    public static Connection newConnection(String dbName) throws Exception {
        return DriverManager.getConnection(
                DB_BASE + dbName + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
                DB_USER, DB_PASSWORD);
    }

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected ObjectMapper objectMapper;
    @Autowired
    protected JdbcTemplate jdbcTemplate;

    protected String login() throws Exception {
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

    protected void disableCaptcha() {
        jdbcTemplate.update("UPDATE sys_security_policy SET captcha_enabled = 0 WHERE current_flag = 1");
    }

    protected JsonNode getData(String url, String token) throws Exception {
        MvcResult result = mockMvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
    }

    protected JsonNode postData(String url, String token, String body) throws Exception {
        MvcResult result = mockMvc.perform(post(url)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
    }

    protected JsonNode putData(String url, String token, String body) throws Exception {
        MvcResult result = mockMvc.perform(put(url)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
    }

    /** 带条件计数。table/where 为测试内常量，参数化值防注入。 */
    protected int count(String table, String where, Object... args) {
        Integer n = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + where, Integer.class, args);
        return n == null ? 0 : n;
    }
}
