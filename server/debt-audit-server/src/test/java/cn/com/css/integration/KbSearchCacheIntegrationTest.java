package cn.com.css.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T11-05 检索缓存与批量检索集成回归：两级缓存命中、索引失效、批量去重、清理留痕与只读角色权限。
 * 用例使用临时知识库与文档，结束后清理片段、文档、知识库与缓存，保证可重复执行。
 */
@SpringBootTest(properties = {AbstractIntegrationTest.DS_URL, AbstractIntegrationTest.DS_USER,
        AbstractIntegrationTest.DS_PASSWORD, AbstractIntegrationTest.DS_LOG})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class KbSearchCacheIntegrationTest extends AbstractIntegrationTest {

    private static final String QUERY = "缓存回归覆盖倍数";
    private static final String QUERY_OTHER = "缓存回归资金用途";
    private static final String LIB_MARKER = "检索缓存回归临时库";
    private static final String DOC_MARKER = "检索缓存回归临时文档.txt";

    private Long tempLibId;
    private Long tempDocId;

    @AfterEach
    void cleanup() {
        if (tempLibId != null) {
            jdbcTemplate.update("DELETE FROM biz_kb_search_cache WHERE lib_id=?", tempLibId);
        }
        if (tempDocId != null) {
            jdbcTemplate.update("DELETE FROM biz_kb_chunk WHERE doc_id=?", tempDocId);
            jdbcTemplate.update("DELETE FROM biz_kb_doc WHERE id=?", tempDocId);
            tempDocId = null;
        }
        if (tempLibId != null) {
            jdbcTemplate.update("DELETE FROM biz_kb_lib WHERE id=?", tempLibId);
            tempLibId = null;
        }
        jdbcTemplate.update("UPDATE sys_security_policy SET captcha_enabled=1 WHERE current_flag=1");
    }

    @Test
    @DisplayName("未登录访问批量检索与缓存接口返回 401")
    void shouldRejectAnonymous() throws Exception {
        mockMvc.perform(get("/api/kb/search-cache/stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/kb/search/batch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"queries\":[\"a\"]}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/kb/search-cache/clear")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("重复检索命中缓存，索引重建后自动失效")
    void shouldCacheSearchAndInvalidateOnReindex() throws Exception {
        String token = login();
        createTempLibAndDoc();
        postData("/api/kb/docs/" + tempDocId + "/index", token, "{}");
        postData("/api/kb/search-cache/clear", token, "{}");

        JsonNode first = search(token, tempLibId, QUERY);
        assertThat(first.size()).isPositive();
        assertThat(count("biz_kb_search_cache", "lib_id=? AND query_text=?", tempLibId, QUERY)).isEqualTo(1);

        JsonNode statsBefore = getData("/api/kb/search-cache/stats", token);
        JsonNode second = search(token, tempLibId, QUERY);
        JsonNode statsAfter = getData("/api/kb/search-cache/stats", token);
        assertThat(second.size()).isEqualTo(first.size());
        assertThat(statsAfter.path("l1Hits").asLong())
                .isEqualTo(statsBefore.path("l1Hits").asLong() + 1);

        postData("/api/kb/libs/" + tempLibId + "/reindex", token, "{}");
        assertThat(count("biz_kb_search_cache", "lib_id=?", tempLibId)).isZero();
    }

    @Test
    @DisplayName("批量检索去重合并重复查询并标注来源")
    void shouldBatchSearchWithReuse() throws Exception {
        String token = login();
        createTempLibAndDoc();
        postData("/api/kb/docs/" + tempDocId + "/index", token, "{}");
        postData("/api/kb/search-cache/clear", token, "{}");

        String body = "{\"queries\":[\"" + QUERY + "\",\" " + QUERY + " \",\"" + QUERY_OTHER + "\"],"
                + "\"libId\":" + tempLibId + ",\"topK\":5}";
        JsonNode batch = postData("/api/kb/search/batch", token, body);

        assertThat(batch.path("total").asInt()).isEqualTo(3);
        assertThat(batch.path("unique").asInt()).isEqualTo(2);
        assertThat(batch.path("computed").asInt()).isEqualTo(2);
        assertThat(batch.path("items").get(0).path("source").asText()).isEqualTo("COMPUTED");
        assertThat(batch.path("items").get(1).path("reused").asBoolean()).isTrue();
        assertThat(batch.path("items").get(1).path("source").asText()).isEqualTo("REUSED");
        assertThat(batch.path("items").get(0).path("results").size()).isPositive();
        assertThat(count("biz_kb_search_cache", "lib_id=?", tempLibId)).isEqualTo(2);
    }

    @Test
    @DisplayName("清理缓存写入审计，只读角色拒绝访问")
    void shouldWriteAuditOnClearAndRejectReadonly() throws Exception {
        String token = login();
        createTempLibAndDoc();
        postData("/api/kb/docs/" + tempDocId + "/index", token, "{}");
        search(token, tempLibId, QUERY);

        int before = count("sys_audit_log", "module='知识库' AND action='清理检索缓存'");
        JsonNode cleared = postData("/api/kb/search-cache/clear", token, "{}");
        assertThat(cleared.asInt()).isPositive();
        assertThat(count("sys_audit_log", "module='知识库' AND action='清理检索缓存'")).isEqualTo(before + 1);
        assertThat(count("biz_kb_search_cache", "lib_id=?", tempLibId)).isZero();

        String readonly = login("auditadmin");
        assertThat(mockMvc.perform(get("/api/kb/search-cache/stats")
                        .header("Authorization", "Bearer " + readonly))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mockMvc.perform(post("/api/kb/search/batch")
                        .header("Authorization", "Bearer " + readonly)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"queries\":[\"a\"]}"))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mockMvc.perform(post("/api/kb/search-cache/clear")
                        .header("Authorization", "Bearer " + readonly))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
    }

    private JsonNode search(String token, Long libId, String query) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/kb/search")
                        .param("query", query)
                        .param("libId", String.valueOf(libId))
                        .param("topK", "5")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
    }

    private void createTempLibAndDoc() {
        String libSql = "INSERT INTO biz_kb_lib (name, parent_id, type, description, status, file_count, chunk_count) "
                + "VALUES (?, 0, '项目', '检索缓存集成回归临时库', 'ENABLED', 1, 0)";
        KeyHolder libKey = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(libSql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, LIB_MARKER);
            return ps;
        }, libKey);
        tempLibId = libKey.getKey() == null ? null : libKey.getKey().longValue();
        assertThat(tempLibId).isNotNull();

        String content = "一、缓存回归\n" + QUERY + "原则上不低于 1.2 倍，"
                + QUERY_OTHER + "应当合规并留存依据。";
        String docSql = "INSERT INTO biz_kb_doc (lib_id, doc_name, file_type, page_count, chunk_count, status, "
                + "source_type, uploader, content_text) VALUES (?, ?, 'TXT', 0, 0, 'PENDING', 'UPLOAD', ?, ?)";
        KeyHolder docKey = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(docSql, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, tempLibId);
            ps.setString(2, DOC_MARKER);
            ps.setString(3, "缓存回归");
            ps.setString(4, content);
            return ps;
        }, docKey);
        tempDocId = docKey.getKey() == null ? null : docKey.getKey().longValue();
        assertThat(tempDocId).isNotNull();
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
