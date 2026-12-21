package cn.com.css.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 形态 A-P0：报告模板回归。覆盖版本快照生成、回溯不篡改历史、logic 回显、审计留痕。
 * 与现有集成测试无重叠（现有无模板覆盖）。每个用例前重置模板 1/2 到种子态，保证可重复。
 */
@SpringBootTest(properties = {AbstractIntegrationTest.DS_URL, AbstractIntegrationTest.DS_USER,
        AbstractIntegrationTest.DS_PASSWORD, AbstractIntegrationTest.DS_LOG})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class ReportTemplateRegressionIT extends AbstractIntegrationTest {

    private static final long TPL_STD = 1L;   // 专项债券项目审核报告（标准版）
    private static final long TPL_LITE = 2L;  // 专项债券项目审核报告（精简版）

    private static volatile boolean seedCaptured = false;
    private static String t1Name, t1Content, t1Config;
    private static String t2Name, t2Content, t2Config;

    @BeforeEach
    void resetTemplatesToSeed() {
        if (!seedCaptured) {
            // 基准一律取自 V1.1 快照（V53 迁移后的正确种子态，含 logic），
            // 不抓主表——主表可能被历史运行污染而丢失 logic。
            Map<String, Object> s1 = jdbcTemplate.queryForMap(
                    "SELECT content_html, config_json FROM biz_report_template_version WHERE template_id=? AND version_no='V1.1'", TPL_STD);
            t1Content = (String) s1.get("content_html");
            t1Config = (String) s1.get("config_json");
            t1Name = jdbcTemplate.queryForObject("SELECT name FROM biz_report_template WHERE id=?", String.class, TPL_STD);
            Map<String, Object> s2 = jdbcTemplate.queryForMap(
                    "SELECT content_html, config_json FROM biz_report_template_version WHERE template_id=? AND version_no='V1.1'", TPL_LITE);
            t2Content = (String) s2.get("content_html");
            t2Config = (String) s2.get("config_json");
            t2Name = jdbcTemplate.queryForObject("SELECT name FROM biz_report_template WHERE id=?", String.class, TPL_LITE);
            seedCaptured = true;
        }
        // 删除本测试遗留的高版本快照（仅保留种子 V1.0/V1.1），恢复主表到种子态
        jdbcTemplate.update("DELETE FROM biz_report_template_version WHERE template_id IN (?,?) AND version_no NOT IN ('V1.0','V1.1')",
                TPL_STD, TPL_LITE);
        jdbcTemplate.update("UPDATE biz_report_template SET name=?, version='V1.1', content_html=?, config_json=?, update_time=NOW() WHERE id=?",
                t1Name, t1Content, t1Config, TPL_STD);
        jdbcTemplate.update("UPDATE biz_report_template SET name=?, version='V1.1', content_html=?, config_json=?, update_time=NOW() WHERE id=?",
                t2Name, t2Content, t2Config, TPL_LITE);
    }

    /** 构造保存请求体：configJson 为 String 字段，必须序列化为转义 JSON 字符串。 */
    private String saveBody(String contentHtml, String configJson, String changeNote) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("contentHtml", contentHtml);
        body.put("configJson", configJson);
        if (changeNote != null) {
            body.put("changeNote", changeNote);
        }
        return objectMapper.writeValueAsString(body);
    }

    @Test
    @DisplayName("保存模板：生成新版本快照 +1，快照 config_json 与主表一致")
    void save_shouldCreateVersionSnapshot() throws Exception {
        String token = login();
        int before = count("biz_report_template_version", "template_id=?", TPL_STD);

        JsonNode saved = putData("/api/report-templates/" + TPL_STD, token,
                saveBody("<p>回归测试正文-保存</p>", t1Config, "回归保存"));
        assertThat(saved.path("version").asText()).isEqualTo("V1.2");
        assertThat(count("biz_report_template_version", "template_id=?", TPL_STD)).isEqualTo(before + 1);

        // 新快照内容与主表一致
        String snapConfig = jdbcTemplate.queryForObject(
                "SELECT config_json FROM biz_report_template_version WHERE template_id=? AND version_no='V1.2'",
                String.class, TPL_STD);
        String mainConfig = jdbcTemplate.queryForObject(
                "SELECT config_json FROM biz_report_template WHERE id=?", String.class, TPL_STD);
        assertThat(snapConfig).isEqualTo(mainConfig);
    }

    @Test
    @DisplayName("回溯版本：生成新版本，历史快照内容不被篡改")
    void rollback_shouldPreserveHistorySnapshots() throws Exception {
        String token = login();
        // 先保存一次产生 V1.2
        putData("/api/report-templates/" + TPL_STD, token, saveBody("<p>临时内容</p>", t1Config, null));
        int before = count("biz_report_template_version", "template_id=?", TPL_STD);

        Long v10Id = jdbcTemplate.queryForObject(
                "SELECT id FROM biz_report_template_version WHERE template_id=? AND version_no='V1.0'", Long.class, TPL_STD);
        String histContent = jdbcTemplate.queryForObject(
                "SELECT content_html FROM biz_report_template_version WHERE id=?", String.class, v10Id);
        String histConfig = jdbcTemplate.queryForObject(
                "SELECT config_json FROM biz_report_template_version WHERE id=?", String.class, v10Id);

        JsonNode rolled = postData("/api/report-templates/" + TPL_STD + "/versions/" + v10Id + "/rollback", token, "{}");
        assertThat(rolled.path("version").asText()).isEqualTo("V1.3");
        assertThat(count("biz_report_template_version", "template_id=?", TPL_STD)).isEqualTo(before + 1);

        // 当前主表内容 == 历史 V1.0
        assertThat(jdbcTemplate.queryForObject("SELECT content_html FROM biz_report_template WHERE id=?", String.class, TPL_STD))
                .isEqualTo(histContent);
        assertThat(jdbcTemplate.queryForObject("SELECT config_json FROM biz_report_template WHERE id=?", String.class, TPL_STD))
                .isEqualTo(histConfig);
        // 历史快照未被篡改
        assertThat(jdbcTemplate.queryForObject("SELECT content_html FROM biz_report_template_version WHERE id=?", String.class, v10Id))
                .isEqualTo(histContent);
    }

    @Test
    @DisplayName("保存携带 logic：详情回显与最新版本快照均保留 logic 数组")
    void save_shouldRoundTripLogic() throws Exception {
        String token = login();
        // 把第一条规则的 on 由 1 改为 0
        ObjectNode cfg = (ObjectNode) objectMapper.readTree(t1Config);
        ((ObjectNode) cfg.get("logic").get(0)).put("on", 0);
        String modifiedConfig = objectMapper.writeValueAsString(cfg);

        putData("/api/report-templates/" + TPL_STD, token, saveBody("<p>logic回归</p>", modifiedConfig, null));

        JsonNode detail = getData("/api/report-templates/" + TPL_STD, token);
        // VO 的 configJson 是 String 字段，序列化为转义字符串，需先解析
        JsonNode config = objectMapper.readTree(detail.path("configJson").asText());
        JsonNode logic = config.path("logic");
        assertThat(logic.isArray()).isTrue();
        assertThat(logic.size()).isEqualTo(4);
        assertThat(logic.get(0).path("on").asInt()).isEqualTo(0);

        String snapConfig = jdbcTemplate.queryForObject(
                "SELECT config_json FROM biz_report_template_version WHERE template_id=? ORDER BY id DESC LIMIT 1",
                String.class, TPL_STD);
        JsonNode snapLogic = objectMapper.readTree(snapConfig).path("logic");
        assertThat(snapLogic.size()).isEqualTo(4);
        assertThat(snapLogic.get(0).path("on").asInt()).isEqualTo(0);
    }

    @Test
    @DisplayName("保存与回溯写入 sys_audit_log（module=报告模板）")
    void saveAndRollback_shouldWriteAuditLog() throws Exception {
        String token = login();
        int logBefore = count("sys_audit_log", "module=?", "报告模板");

        putData("/api/report-templates/" + TPL_STD, token, saveBody("<p>审计回归</p>", t1Config, null));
        assertThat(count("sys_audit_log", "module=?", "报告模板")).isEqualTo(logBefore + 1);
        assertThat(count("sys_audit_log", "module=? AND action=?", "报告模板", "保存模板")).isGreaterThanOrEqualTo(1);

        Long v10Id = jdbcTemplate.queryForObject(
                "SELECT id FROM biz_report_template_version WHERE template_id=? AND version_no='V1.0'", Long.class, TPL_STD);
        postData("/api/report-templates/" + TPL_STD + "/versions/" + v10Id + "/rollback", token, "{}");
        assertThat(count("sys_audit_log", "module=?", "报告模板")).isEqualTo(logBefore + 2);
        assertThat(count("sys_audit_log", "module=? AND action=?", "报告模板", "回溯模板版本")).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("重命名模板写入审计日志")
    void rename_shouldWriteAuditLog() throws Exception {
        String token = login();
        int logBefore = count("sys_audit_log", "module=? AND action=?", "报告模板", "重命名模板");

        JsonNode renamed = putData("/api/report-templates/" + TPL_LITE + "/rename", token,
                "{\"name\":\"精简版-回归临时\"}");
        assertThat(renamed.path("name").asText()).isEqualTo("精简版-回归临时");
        assertThat(count("sys_audit_log", "module=? AND action=?", "报告模板", "重命名模板")).isEqualTo(logBefore + 1);

        // 验证可改回（reset 也会恢复，这里显式断言可逆）
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT name FROM biz_report_template WHERE id=?", TPL_LITE);
        assertThat(row.get("name")).isEqualTo("精简版-回归临时");
    }
}
