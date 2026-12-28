package cn.com.css.integration;

import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.service.IndicatorExtractService;
import cn.com.css.biz.service.KbService;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 项目知识库检索口径集成测试：真实 MySQL（debt_audit_it）+ 权限链路，
 * 验证按 project_id 绑定项目级知识库检索、无项目库回落全库、解析回填落项目库。
 */
@SpringBootTest(properties = {AbstractIntegrationTest.DS_URL, AbstractIntegrationTest.DS_USER,
        AbstractIntegrationTest.DS_PASSWORD, AbstractIntegrationTest.DS_LOG})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class ProjectKnowledgeIntegrationTest extends AbstractIntegrationTest {

    private static final long PROJECT_ID = 990001L;
    private static final String PROJECT_NAME = "项目知识库检索集成验证";
    private static final String LIB_NAME = "项目知识库检索集成验证库";
    private static final String DOC_NAME = "项目知识库检索集成验证文档.pdf";
    private static final String CHUNK_TEXT = "项目知识库检索集成验证片段：实施方案规范性核查结论。";

    @Autowired
    private KbService kbService;

    @Autowired
    private IndicatorExtractService indicatorExtractService;

    public static boolean dbAvailable() {
        return AbstractIntegrationTest.dbAvailable();
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM biz_kb_chunk WHERE lib_id IN "
                + "(SELECT id FROM biz_kb_lib WHERE name = ?)", LIB_NAME);
        jdbcTemplate.update("DELETE FROM biz_kb_doc WHERE lib_id IN "
                + "(SELECT id FROM biz_kb_lib WHERE name = ?)", LIB_NAME);
        jdbcTemplate.update("DELETE FROM biz_kb_lib WHERE name = ?", LIB_NAME);
        jdbcTemplate.update("DELETE FROM biz_project WHERE id = ?", PROJECT_ID);
    }

    @Test
    @DisplayName("有项目级知识库时只在项目库检索并返回 PROJECT 口径")
    void shouldSearchInsideProjectLib() throws Exception {
        insertProjectLib();
        String token = login();

        JsonNode data = getData("/api/task-runs/tasks/1/projects/" + PROJECT_ID + "/knowledge", token);

        assertThat(data.path("scope").asText()).isEqualTo("PROJECT");
        assertThat(data.path("libName").asText()).isEqualTo(LIB_NAME);
        assertThat(data.path("results").isEmpty()).isFalse();
        assertThat(data.path("results").get(0).path("docName").asText()).isEqualTo(DOC_NAME);
    }

    @Test
    @DisplayName("无项目级知识库时回落全库检索并返回 GLOBAL 口径")
    void shouldFallbackToGlobalSearch() throws Exception {
        String token = login();

        JsonNode data = getData("/api/task-runs/tasks/1/projects/" + PROJECT_ID + "/knowledge", token);

        assertThat(data.path("scope").asText()).isEqualTo("GLOBAL");
        assertThat(data.hasNonNull("libId")).isFalse();
    }

    @Test
    @DisplayName("项目检索服务只返回绑定项目库内的片段")
    void shouldSearchProjectLibViaService() {
        insertProjectLib();
        Long libId = jdbcTemplate.queryForObject(
                "SELECT id FROM biz_kb_lib WHERE name = ?", Long.class, LIB_NAME);

        KbService.ProjectSearchResult result =
                kbService.searchProject("实施方案规范性", PROJECT_ID, 5);

        assertThat(result.lib()).isNotNull();
        assertThat(result.lib().getId()).isEqualTo(libId);
        assertThat(result.results()).hasSize(1);
        assertThat(result.results().get(0).getDocName()).isEqualTo(DOC_NAME);
    }

    @Test
    @DisplayName("指标提取兜底上下文按项目库检索并返回 PROJECT 范围")
    void shouldRetrieveIndicatorContextFromProjectLib() {
        insertProjectLib();
        Long libId = jdbcTemplate.queryForObject(
                "SELECT id FROM biz_kb_lib WHERE name = ?", Long.class, LIB_NAME);

        IndicatorExtractService.Context context = indicatorExtractService.retrieveContext(
                PROJECT_NAME, DOC_NAME, PROJECT_ID);

        assertThat(context.scope()).isEqualTo("PROJECT");
        assertThat(context.libId()).isEqualTo(libId);
        assertThat(context.libName()).isEqualTo(LIB_NAME);
        assertThat(context.hitCount()).isGreaterThan(0);
        assertThat(context.text()).contains(CHUNK_TEXT);
    }

    @Test
    @DisplayName("解析回填带项目归属时写入项目级知识库")
    void shouldBackfillIntoProjectLib() {
        insertProjectLib();
        Long libId = jdbcTemplate.queryForObject(
                "SELECT id FROM biz_kb_lib WHERE name = ?", Long.class, LIB_NAME);

        BizKbDoc doc = kbService.backfillFromParse(DOC_NAME, 12, "解析正文：实施方案合规。", PROJECT_ID);

        assertThat(doc.getLibId()).isEqualTo(libId);
    }

    private void insertProjectLib() {
        jdbcTemplate.update("INSERT INTO biz_project (id, project_code, project_name, apply_amount, material_completeness, status) "
                + "VALUES (?,?,?,0,0,1) ON DUPLICATE KEY UPDATE project_name = VALUES(project_name)",
                PROJECT_ID, "IT-990001", PROJECT_NAME);
        jdbcTemplate.update("INSERT INTO biz_kb_lib (name, parent_id, type, status, file_count, chunk_count, "
                + "scope, project_id) VALUES (?,0,'项目','ENABLED',1,1,'PROJECT',?)", LIB_NAME, PROJECT_ID);
        Long libId = jdbcTemplate.queryForObject(
                "SELECT id FROM biz_kb_lib WHERE name = ?", Long.class, LIB_NAME);
        jdbcTemplate.update("INSERT INTO biz_kb_doc (lib_id, doc_name, file_type, page_count, chunk_count, "
                + "status, source_type, uploader) VALUES (?,?, 'PDF', 12, 1, 'INDEXED', 'PARSE', 'IT')", libId, DOC_NAME);
        Long docId = jdbcTemplate.queryForObject(
                "SELECT id FROM biz_kb_doc WHERE doc_name = ? AND lib_id = ?", Long.class, DOC_NAME, libId);
        jdbcTemplate.update("INSERT INTO biz_kb_chunk (doc_id, lib_id, chunk_no, page_no, section, content, char_count) "
                + "VALUES (?,?,1,3,'实施方案',?,?)", docId, libId, CHUNK_TEXT, CHUNK_TEXT.length());
    }
}
