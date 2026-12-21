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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T11-01 RAG 评测集成回归：权限、问题集写入与审计留痕、评测落批次与明细、明细导出。
 * 依赖 debt_audit_it 中的种子知识库片段（V10），用例结束后清理本次创建的问题集与批次，保证可重复执行。
 */
@SpringBootTest(properties = {AbstractIntegrationTest.DS_URL, AbstractIntegrationTest.DS_USER,
        AbstractIntegrationTest.DS_PASSWORD, AbstractIntegrationTest.DS_LOG})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class RagEvalIntegrationTest extends AbstractIntegrationTest {

    private static final String MODULE = "RAG 评测";

    private final List<Long> caseIds = new ArrayList<>();
    private final List<Long> batchIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long batchId : batchIds) {
            jdbcTemplate.update("DELETE FROM biz_rag_eval_detail WHERE batch_id=?", batchId);
            jdbcTemplate.update("DELETE FROM biz_rag_eval_batch WHERE id=?", batchId);
        }
        for (Long caseId : caseIds) {
            jdbcTemplate.update("DELETE FROM biz_rag_eval_case WHERE id=?", caseId);
        }
        caseIds.clear();
        batchIds.clear();
    }

    @Test
    @DisplayName("未登录访问评测接口返回 401")
    void shouldRejectAnonymous() throws Exception {
        mockMvc.perform(get("/api/ai/rag-eval/cases"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/ai/rag-eval/run"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/ai/rag-eval/board"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/ai/rag-eval/compare")
                        .param("baseId", "1").param("targetId", "2"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("看板与批次对比只读可用，不写审计留痕")
    void shouldExposeBoardAndCompare() throws Exception {
        String token = login();
        Map<String, Object> seed = jdbcTemplate.queryForMap(
                "SELECT doc_id, content FROM biz_kb_chunk ORDER BY id LIMIT 1");
        long docId = ((Number) seed.get("doc_id")).longValue();
        String content = String.valueOf(seed.get("content")).replace("\n", " ").trim();
        String question = content.substring(0, Math.min(20, content.length()));

        long caseId = postData("/api/ai/rag-eval/cases", token,
                caseBody(question, question, docId, 5, "ENABLED")).path("id").asLong();
        caseIds.add(caseId);
        long baseId = postData("/api/ai/rag-eval/run", token, "{\"topK\":5}").path("id").asLong();
        batchIds.add(baseId);
        long targetId = postData("/api/ai/rag-eval/run", token, "{\"topK\":5}").path("id").asLong();
        batchIds.add(targetId);

        int auditBefore = count("sys_audit_log", "module=?", MODULE);
        JsonNode board = getData("/api/ai/rag-eval/board?limit=5", token);
        assertThat(board.path("limit").asInt()).isEqualTo(5);
        assertThat(board.path("latest").path("batchNo").asText()).isNotBlank();
        assertThat(board.path("trend").isArray()).isTrue();
        assertThat(board.path("trend").size()).isGreaterThanOrEqualTo(2);
        assertThat(board.path("byLib").size()).isGreaterThanOrEqualTo(1);
        assertThat(board.path("byMethod").size()).isGreaterThanOrEqualTo(1);

        JsonNode compare = getData("/api/ai/rag-eval/compare?baseId=" + baseId
                + "&targetId=" + targetId, token);
        assertThat(compare.path("base").path("batchNo").asText()).isNotBlank();
        assertThat(compare.path("target").path("batchNo").asText()).isNotBlank();
        assertThat(compare.path("delta").path("hitRate").isNumber()).isTrue();
        assertThat(compare.path("counts").path("common").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(compare.path("warnings").size()).isZero();
        assertThat(compare.path("items").isArray()).isTrue();
        assertThat(compare.path("items").size()).isGreaterThanOrEqualTo(1);
        assertThat(count("sys_audit_log", "module=?", MODULE)).isEqualTo(auditBefore);
    }

    @Test
    @DisplayName("新增问题集落库并写审计留痕")
    void shouldCreateCaseAndWriteAudit() throws Exception {
        String token = login();
        int before = count("sys_audit_log", "module=? AND action=?", MODULE, "新增评测问题");

        JsonNode created = postData("/api/ai/rag-eval/cases", token,
                caseBody("资金管理办法的适用范围是什么", "适用范围|基本原则", null, 5, "ENABLED"));
        long id = created.path("id").asLong();
        caseIds.add(id);
        assertThat(id).isPositive();
        assertThat(created.path("question").asText()).isEqualTo("资金管理办法的适用范围是什么");
        assertThat(created.path("status").asText()).isEqualTo("ENABLED");
        assertThat(created.path("libName").asText()).isEqualTo("全部知识库");
        assertThat(count("sys_audit_log", "module=? AND action=?", MODULE, "新增评测问题"))
                .isEqualTo(before + 1);

        JsonNode cases = getData("/api/ai/rag-eval/cases", token);
        assertThat(cases.isArray()).isTrue();
        assertThat(cases.findValuesAsText("question")).contains("资金管理办法的适用范围是什么");
    }

    @Test
    @DisplayName("执行评测按口径落批次与明细，停用题目不参与")
    void shouldRunEvaluationAndPersistResults() throws Exception {
        String token = login();
        Map<String, Object> seed = jdbcTemplate.queryForMap(
                "SELECT doc_id, content FROM biz_kb_chunk ORDER BY id LIMIT 1");
        long docId = ((Number) seed.get("doc_id")).longValue();
        String content = String.valueOf(seed.get("content")).replace("\n", " ").trim();
        String question = content.substring(0, Math.min(20, content.length()));

        long enabledId = postData("/api/ai/rag-eval/cases", token,
                caseBody(question, question, docId, 5, "ENABLED")).path("id").asLong();
        caseIds.add(enabledId);
        long disabledId = postData("/api/ai/rag-eval/cases", token,
                caseBody("停用题目不应参与评测", "停用", null, 5, "DISABLED")).path("id").asLong();
        caseIds.add(disabledId);

        int detailBefore = count("biz_rag_eval_detail", "batch_id > 0");
        JsonNode batch = postData("/api/ai/rag-eval/run", token, "{\"topK\":5}");
        long batchId = batch.path("id").asLong();
        batchIds.add(batchId);

        assertThat(batchId).isPositive();
        assertThat(batch.path("batchNo").asText()).startsWith("RAG-");
        assertThat(batch.path("caseTotal").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(batch.path("citationCaseCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(batch.path("hitCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(batch.path("operator").asText()).isEqualTo("张伟（系统管理员）");

        JsonNode details = getData("/api/ai/rag-eval/batches/" + batchId + "/details", token);
        assertThat(details.isArray()).isTrue();
        assertThat(details.size()).isEqualTo(batch.path("caseTotal").asInt());
        JsonNode target = null;
        for (JsonNode item : details) {
            assertThat(item.path("question").asText()).isNotEqualTo("停用题目不应参与评测");
            if (item.path("question").asText().equals(question)) {
                target = item;
            }
        }
        assertThat(target).isNotNull();
        assertThat(target.path("hit").asInt()).isEqualTo(1);
        assertThat(target.path("recallRate").asDouble()).isEqualTo(1.0);
        assertThat(target.path("citationOk").asInt()).isEqualTo(1);
        assertThat(target.path("expectedCited").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(count("biz_rag_eval_detail", "batch_id > 0")).isEqualTo(detailBefore + details.size());
        JsonNode batches = getData("/api/ai/rag-eval/batches", token);
        assertThat(batches.isArray()).isTrue();
        assertThat(batches.findValuesAsText("batchNo")).contains(batch.path("batchNo").asText());
    }

    @Test
    @DisplayName("导出评测明细 CSV 含批次与逐题指标")
    void shouldExportDetailCsv() throws Exception {
        String token = login();
        long caseId = postData("/api/ai/rag-eval/cases", token,
                caseBody("导出回归问题", "导出", null, 5, "ENABLED")).path("id").asLong();
        caseIds.add(caseId);
        JsonNode batch = postData("/api/ai/rag-eval/run", token, "{\"topK\":3}");
        long batchId = batch.path("id").asLong();
        batchIds.add(batchId);

        MvcResult result = mockMvc.perform(get("/api/ai/rag-eval/batches/" + batchId + "/export")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String csv = result.getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(result.getResponse().getHeader("Content-Disposition")).contains("RAG");
        assertThat(result.getResponse().getContentType()).contains("text/csv");
        assertThat(csv).startsWith("\uFEFF");
        assertThat(csv).contains(batch.path("batchNo").asText());
        assertThat(csv).contains("导出回归问题");
        assertThat(csv).contains("参与题数");
        assertThat(count("sys_audit_log", "module=? AND action=?", MODULE, "导出评测明细")).isPositive();
    }

    private String caseBody(String question, String keywords, Long docId, Integer topK, String status)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("question", question);
        body.put("expectedKeywords", keywords);
        body.put("expectedDocId", docId);
        body.put("topK", topK);
        body.put("status", status);
        return objectMapper.writeValueAsString(body);
    }
}
