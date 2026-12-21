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
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T11-04 切片策略集成回归：策略读取、试算预览、按库批量重建与审计留痕、只读角色权限。
 * 用例使用临时知识库与文档，结束后清理片段、文档与知识库，保证可重复执行。
 */
@SpringBootTest(properties = {AbstractIntegrationTest.DS_URL, AbstractIntegrationTest.DS_USER,
        AbstractIntegrationTest.DS_PASSWORD, AbstractIntegrationTest.DS_LOG})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class KbSliceStrategyIntegrationTest extends AbstractIntegrationTest {

    private static final String MODULE = "知识库";
    private static final String ACTION = "按切片策略批量重建";
    private static final String LIB_MARKER = "切片策略回归临时库";
    private static final String DOC_MARKER = "切片策略回归临时文档.txt";

    private Long tempLibId;
    private Long tempDocId;

    @AfterEach
    void cleanup() {
        if (tempDocId != null) {
            Integer chunks = count("biz_kb_chunk", "doc_id=?", tempDocId);
            Integer libId = jdbcTemplate.queryForObject(
                    "SELECT lib_id FROM biz_kb_doc WHERE id=?", Integer.class, tempDocId);
            jdbcTemplate.update("DELETE FROM biz_kb_chunk WHERE doc_id=?", tempDocId);
            jdbcTemplate.update("DELETE FROM biz_kb_doc WHERE id=?", tempDocId);
            if (libId != null) {
                jdbcTemplate.update("UPDATE biz_kb_lib SET chunk_count=GREATEST(0, chunk_count-?), "
                        + "file_count=GREATEST(0, file_count-1) WHERE id=?", chunks, libId);
            }
            tempDocId = null;
        }
        if (tempLibId != null) {
            jdbcTemplate.update("DELETE FROM biz_kb_chunk WHERE lib_id=?", tempLibId);
            jdbcTemplate.update("DELETE FROM biz_kb_doc WHERE lib_id=?", tempLibId);
            jdbcTemplate.update("DELETE FROM biz_kb_lib WHERE id=?", tempLibId);
            tempLibId = null;
        }
        jdbcTemplate.update("UPDATE sys_security_policy SET captcha_enabled=1 WHERE current_flag=1");
    }

    @Test
    @DisplayName("未登录访问切片策略接口返回 401")
    void shouldRejectAnonymous() throws Exception {
        mockMvc.perform(get("/api/kb/slice-strategy")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/kb/slice-preview")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/kb/libs/1/reindex")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("读取生效切片策略并暴露参数键与取值范围")
    void shouldExposeSliceStrategy() throws Exception {
        String token = login();

        JsonNode strategy = getData("/api/kb/slice-strategy", token);

        assertThat(strategy.path("chunkSize").asInt()).isEqualTo(500);
        assertThat(strategy.path("overlap").asInt()).isEqualTo(80);
        assertThat(strategy.path("sectionMax").asInt()).isPositive();
        assertThat(strategy.path("tableMax").asInt()).isPositive();
        assertThat(strategy.path("headingDetect").asBoolean()).isTrue();
        assertThat(strategy.path("paramKeys").size()).isEqualTo(5);
        assertThat(strategy.path("notice").asText()).contains("参数配置");
    }

    @Test
    @DisplayName("切片试算按章节与表格标注片段，参数仅试算不落库")
    void shouldPreviewWithTableAndHeading() throws Exception {
        String token = login();
        createTempLibAndDoc();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("docId", tempDocId);
        body.put("chunkSize", 300);
        body.put("overlap", 20);
        JsonNode preview = postData("/api/kb/slice-preview", token, objectMapper.writeValueAsString(body));

        assertThat(preview.path("source").asText()).isEqualTo("DOC");
        assertThat(preview.path("chunkSize").asInt()).isEqualTo(300);
        assertThat(preview.path("overlap").asInt()).isEqualTo(20);
        assertThat(preview.path("tableCount").asInt()).isEqualTo(1);
        assertThat(preview.path("textCount").asInt()).isPositive();
        assertThat(preview.path("items").size()).isEqualTo(preview.path("total").asInt());
        assertThat(preview.path("items").get(0).path("section").asText()).contains("测算范围");
        assertThat(count("biz_kb_chunk", "doc_id=?", tempDocId)).isZero();
        assertThat(count("sys_audit_log", "module=? AND action=?", MODULE, "切片试算")).isZero();
    }

    @Test
    @DisplayName("按知识库批量重建写入片段与策略列并留审计，只读角色拒绝")
    void shouldReindexLibAndWriteAudit() throws Exception {
        String token = login();
        createTempLibAndDoc();

        int before = count("sys_audit_log", "module=? AND action=?", MODULE, ACTION);
        JsonNode result = postData("/api/kb/libs/" + tempLibId + "/reindex", token, "{}");

        assertThat(result.path("libId").asLong()).isEqualTo(tempLibId);
        assertThat(result.path("total").asInt()).isEqualTo(1);
        assertThat(result.path("success").asInt()).isEqualTo(1);
        assertThat(result.path("failed").asInt()).isZero();
        assertThat(result.path("chunkCount").asInt()).isPositive();
        assertThat(count("sys_audit_log", "module=? AND action=?", MODULE, ACTION)).isEqualTo(before + 1);

        assertThat(count("biz_kb_chunk", "doc_id=? AND chunk_type='TABLE'", tempDocId)).isEqualTo(1);
        assertThat(count("biz_kb_chunk", "doc_id=? AND char_count > 0", tempDocId))
                .isEqualTo(count("biz_kb_chunk", "doc_id=?", tempDocId));
        Integer chunkSize = jdbcTemplate.queryForObject(
                "SELECT chunk_size FROM biz_kb_doc WHERE id=?", Integer.class, tempDocId);
        Integer chunkOverlap = jdbcTemplate.queryForObject(
                "SELECT chunk_overlap FROM biz_kb_doc WHERE id=?", Integer.class, tempDocId);
        assertThat(chunkSize).isEqualTo(500);
        assertThat(chunkOverlap).isEqualTo(80);

        String readonly = login("auditadmin");
        assertThat(mockMvc.perform(get("/api/kb/slice-strategy")
                        .header("Authorization", "Bearer " + readonly))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mockMvc.perform(post("/api/kb/libs/" + tempLibId + "/reindex")
                        .header("Authorization", "Bearer " + readonly))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
    }

    private void createTempLibAndDoc() {
        String libSql = "INSERT INTO biz_kb_lib (name, parent_id, type, description, status, file_count, chunk_count) "
                + "VALUES (?, 0, '项目', '切片策略集成回归临时库', 'ENABLED', 1, 0)";
        KeyHolder libKey = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(libSql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, LIB_MARKER);
            return ps;
        }, libKey);
        tempLibId = libKey.getKey() == null ? null : libKey.getKey().longValue();
        assertThat(tempLibId).isNotNull();

        String content = "一、测算范围\n项目收益应当覆盖债券本息，测算期与债券期限匹配。\n"
                + "| 项目 | 金额 |\n| 租金收入 | 3120 |\n| 服务费收入 | 480 |\n"
                + "二、覆盖倍数\n本息覆盖倍数原则上不低于 1.2 倍。";
        String docSql = "INSERT INTO biz_kb_doc (lib_id, doc_name, file_type, page_count, chunk_count, status, "
                + "source_type, uploader, content_text) VALUES (?, ?, 'TXT', 0, 0, 'PENDING', 'UPLOAD', ?, ?)";
        KeyHolder docKey = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(docSql, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, tempLibId);
            ps.setString(2, DOC_MARKER);
            ps.setString(3, "切片回归");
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
