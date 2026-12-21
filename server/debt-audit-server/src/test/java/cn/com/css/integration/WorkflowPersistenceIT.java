package cn.com.css.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 形态 A-P0：编排缺口回归（DB 持久化断言，与 WorkflowDslIntegrationTest 的 API 层断言互补，不重复）。
 *   - 正式 run 落库 trigger_type=MANUAL 的成功记录
 *   - debugRun 落库 trigger_type=DEBUG 且命中断点暂停
 *   - debugNode 为无状态调试，不落库执行记录
 * 全部采用 before/after 增量计数，兼容 debt_audit_it 已有历史数据。
 */
@SpringBootTest(properties = {AbstractIntegrationTest.DS_URL, AbstractIntegrationTest.DS_USER,
        AbstractIntegrationTest.DS_PASSWORD, AbstractIntegrationTest.DS_LOG})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class WorkflowPersistenceIT extends AbstractIntegrationTest {

    private long standardId;

    @BeforeEach
    void resolveStandardFlow() {
        standardId = jdbcTemplate.queryForObject(
                "SELECT id FROM biz_workflow WHERE name=?", Long.class, "标准审核流程");
    }

    @Test
    @DisplayName("正式 run：落库 trigger_type=MANUAL 的成功执行记录，end_time 非空")
    void formalRun_shouldPersistManualCompletedRun() throws Exception {
        String token = login();
        int before = count("biz_workflow_run", "workflow_id=? AND trigger_type='MANUAL'", standardId);

        JsonNode run = postData("/api/workflows/" + standardId + "/run", token,
                "{\"input\":{\"projectId\":123}}");
        assertThat(run.path("status").asText()).isEqualTo("SUCCESS");
        assertThat(count("biz_workflow_run", "workflow_id=? AND trigger_type='MANUAL'", standardId)).isEqualTo(before + 1);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT trigger_type, status, end_time FROM biz_workflow_run "
                        + "WHERE workflow_id=? AND trigger_type='MANUAL' ORDER BY id DESC LIMIT 1", standardId);
        assertThat(row.get("trigger_type")).isEqualTo("MANUAL");
        assertThat(row.get("status")).isEqualTo("SUCCESS");
        assertThat(row.get("end_time")).isNotNull();
    }

    @Test
    @DisplayName("debugRun：落库 trigger_type=DEBUG，命中断点暂停（paused=1，end_time 为空）")
    void debugRun_shouldPersistPausedDebugRun() throws Exception {
        String token = login();
        int before = count("biz_workflow_run", "workflow_id=? AND trigger_type='DEBUG'", standardId);

        JsonNode paused = postData("/api/workflows/" + standardId + "/debug/run", token,
                "{\"input\":{\"projectId\":123},\"breakpoints\":[\"n2\"]}");
        assertThat(paused.path("status").asText()).isEqualTo("PAUSED");
        assertThat(count("biz_workflow_run", "workflow_id=? AND trigger_type='DEBUG'", standardId)).isEqualTo(before + 1);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT trigger_type, paused, pending_node_id, breakpoints_json, debug_state_json, end_time "
                        + "FROM biz_workflow_run WHERE workflow_id=? AND trigger_type='DEBUG' ORDER BY id DESC LIMIT 1",
                standardId);
        assertThat(row.get("trigger_type")).isEqualTo("DEBUG");
        assertThat(String.valueOf(row.get("paused"))).isIn("1", "true");
        assertThat(row.get("pending_node_id")).isEqualTo("n2");
        assertThat(row.get("breakpoints_json")).isNotNull();
        assertThat(row.get("debug_state_json")).isNotNull();
        assertThat(row.get("end_time")).isNull();
    }

    @Test
    @DisplayName("debugNode：单节点调试不落库执行记录（仅返回计算结果）")
    void debugNode_shouldNotPersistRunRow() throws Exception {
        String token = login();
        int before = count("biz_workflow_run", "workflow_id=?", standardId);

        JsonNode node = postData("/api/workflows/" + standardId + "/debug/node", token,
                "{\"nodeId\":\"n1\",\"input\":{\"projectId\":123}}");
        assertThat(node.path("trace").path("status").asText()).isEqualTo("SUCCESS");

        assertThat(count("biz_workflow_run", "workflow_id=?", standardId)).isEqualTo(before);
    }
}
