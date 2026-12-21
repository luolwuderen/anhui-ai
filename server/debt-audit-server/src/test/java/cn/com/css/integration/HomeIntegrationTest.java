package cn.com.css.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 首页工作台集成测试：真实 MySQL + 权限链路，验证聚合 SQL 与四个首页接口可用。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=${IT_DB_URL:jdbc:mysql://127.0.0.1:3307/debt_audit_it?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true}",
        "spring.datasource.username=${IT_DB_USER:root}",
        "spring.datasource.password=${IT_DB_PASSWORD:123456}",
        "logging.level.cn.com.css=warn"
})
@AutoConfigureMockMvc
@EnabledIf("dbAvailable")
class HomeIntegrationTest {

    private static final String BASE_URL = System.getenv().getOrDefault("IT_DB_BASE", "jdbc:mysql://127.0.0.1:3307/");
    private static final String DB_USER = System.getenv().getOrDefault("IT_DB_USER", "root");
    private static final String DB_PASSWORD = System.getenv().getOrDefault("IT_DB_PASSWORD", "123456");
    private static boolean available;

    static {
        try (Connection connection = DriverManager.getConnection(
                BASE_URL + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
                DB_USER, DB_PASSWORD)) {
            connection.createStatement().execute(
                    "CREATE DATABASE IF NOT EXISTS debt_audit_it DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci");
            available = true;
        } catch (Exception exception) {
            available = false;
        }
    }

    static boolean dbAvailable() {
        return available;
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("首页概览与三个下钻接口返回真实聚合数据")
    void shouldReturnHomeAggregates() throws Exception {
        String token = login("admin");

        JsonNode overview = getData("/api/home/overview", token);
        assertThat(overview.path("pendingProjectCount").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(overview.path("totalProjectCount").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(overview.path("includedProjectCount").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(overview.path("coverageRate").asInt()).isBetween(0, 100);
        assertThat(overview.path("recentRuns").isArray()).isTrue();

        assertThat(getData("/api/home/pending-projects", token).isArray()).isTrue();
        assertThat(getData("/api/home/batch-stats", token).isArray()).isTrue();
        assertThat(getData("/api/home/task-coverage", token).isArray()).isTrue();
    }

    @Test
    @DisplayName("三员工作台按角色权限隔离并返回真实聚合数据")
    void shouldReturnRoleScopedWorkbenches() throws Exception {
        String sysToken = login("admin");
        JsonNode system = getData("/api/home/workbench/system", sysToken);
        assertThat(system.path("totalUsers").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(system.path("weeklyEvents")).hasSize(7);
        assertThat(system.path("services").isArray()).isTrue();
        assertThat(system.path("resources").isArray()).isTrue();
        assertThat(system.path("todos").isArray()).isTrue();
        JsonNode systemSummary = getData("/api/home/workbench/summary?type=system", sysToken);
        assertThat(systemSummary.path("title").asText()).isEqualTo("系统管理工作台摘要");
        assertThat(systemSummary.path("html").asText()).contains("近 7 日操作审计");
        // V75 起系统管理员可在侧栏查看角色管理/用户授权等页面，安全态势工作台为只读可见
        assertThat(getStatus("/api/home/workbench/security", sysToken)).isEqualTo(200);

        String secToken = login("secadmin");
        JsonNode security = getData("/api/home/workbench/security", secToken);
        assertThat(security.path("grantCompletionRate").asInt()).isBetween(0, 100);
        assertThat(security.path("weeklyGrants")).hasSize(7);
        assertThat(security.path("loginTrend")).hasSize(7);
        assertThat(security.path("roleDistribution").isArray()).isTrue();
        assertThat(getData("/api/home/workbench/summary?type=security", secToken)
                .path("html").asText()).contains("近 7 日授权与登录态势");
        assertThat(getStatus("/api/home/workbench/system", secToken)).isEqualTo(403);

        String auditToken = login("auditadmin");
        JsonNode audit = getData("/api/home/workbench/audit", auditToken);
        assertThat(audit.path("todayLogCount").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(audit.path("weeklyLogs")).hasSize(7);
        assertThat(audit.path("moduleStats").isArray()).isTrue();
        assertThat(audit.path("operatorTop").isArray()).isTrue();
        assertThat(getData("/api/home/workbench/summary?type=audit", auditToken)
                .path("html").asText()).contains("近 7 日日志趋势");
        assertThat(getStatus("/api/home/workbench/security", auditToken)).isEqualTo(403);
    }

    @Test
    @DisplayName("审计工作台返回检索统计、模块清单与哈希链校验结果")
    void shouldReturnAuditWorkbenchInsight() throws Exception {
        String sysToken = login("admin");
        String secToken = login("secadmin");
        String auditToken = login("auditadmin");

        JsonNode analysis = getData("/api/system/audit/workbench/analysis", auditToken);
        assertThat(analysis.path("summary").path("total").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(analysis.path("trend")).hasSize(7);
        assertThat(analysis.path("hourStats")).hasSize(24);
        assertThat(analysis.path("previousSummary").path("total").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(analysis.path("previousRangeLabel").asText()).contains("至");
        assertThat(analysis.path("moduleStats").isArray()).isTrue();
        assertThat(analysis.path("operatorTop").isArray()).isTrue();
        assertThat(analysis.path("rangeLabel").asText()).contains("至");
        assertThat(analysis.path("thresholds").path("nightStart").asInt()).isEqualTo(22);
        assertThat(analysis.path("thresholds").path("nightEnd").asInt()).isEqualTo(6);
        assertThat(analysis.path("thresholds").path("failRate").asInt()).isGreaterThan(0);
        assertThat(analysis.path("thresholds").path("note").asText()).contains("夜间时段");

        assertThat(getData("/api/system/audit/workbench/modules", auditToken).isArray()).isTrue();

        JsonNode anomalies = getData("/api/system/audit/workbench/anomalies", auditToken);
        assertThat(anomalies.path("failedLoginTotal").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(anomalies.path("failedLoginTop").isArray()).isTrue();
        assertThat(anomalies.path("frequentOperators").isArray()).isTrue();
        assertThat(anomalies.path("deniedGrants").isArray()).isTrue();
        assertThat(anomalies.path("nightOperators").isArray()).isTrue();
        assertThat(anomalies.path("thresholds").path("frequentFactor").asInt()).isGreaterThan(0);
        assertThat(anomalies.path("note").asText()).isNotBlank();

        JsonNode loginCheck = getData("/api/system/audit/workbench/login-check?username=auditadmin", auditToken);
        assertThat(loginCheck.path("username").asText()).isEqualTo("auditadmin");
        assertThat(loginCheck.path("total").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(loginCheck.path("failed").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(loginCheck.path("activeSessionCount").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(loginCheck.path("sessionIps").isArray()).isTrue();
        assertThat(loginCheck.path("events").isArray()).isTrue();
        assertThat(loginCheck.path("note").asText()).contains("在线会话");

        JsonNode timeline = getData("/api/system/audit/workbench/timeline?username=auditadmin", auditToken);
        assertThat(timeline.path("username").asText()).isEqualTo("auditadmin");
        assertThat(timeline.path("rangeLabel").asText()).contains("至");
        assertThat(timeline.path("events").isArray()).isTrue();
        assertThat(timeline.path("note").asText()).contains("登录日志");

        JsonNode report = getData("/api/system/audit/workbench/report", auditToken);
        assertThat(report.path("title").asText()).isEqualTo("审计摘要报告");
        assertThat(report.path("generatedAt").asText()).isNotBlank();
        assertThat(report.path("html").asText()).contains("审计摘要报告").contains("阈值口径");
        long archiveId = report.path("archiveId").asLong();
        assertThat(archiveId).isGreaterThan(0);

        JsonNode reportArchives = getData("/api/system/audit/workbench/reports", auditToken);
        assertThat(reportArchives.isArray()).isTrue();
        assertThat(reportArchives.findValuesAsText("id")).contains(String.valueOf(archiveId));
        JsonNode archiveDetail = getData("/api/system/audit/workbench/reports/" + archiveId, auditToken);
        assertThat(archiveDetail.path("id").asLong()).isEqualTo(archiveId);
        assertThat(archiveDetail.path("generatedBy").asText()).isEqualTo("auditadmin");
        assertThat(archiveDetail.path("html").asText()).contains("审计摘要报告").contains("阈值口径");
        assertThat(getStatus("/api/system/audit/workbench/reports", sysToken)).isEqualTo(403);
        assertThat(getStatus("/api/system/audit/workbench/reports/" + archiveId, sysToken)).isEqualTo(403);

        JsonNode report2 = getData("/api/system/audit/workbench/report?result=FAIL", auditToken);
        long archiveId2 = report2.path("archiveId").asLong();
        assertThat(archiveId2).isGreaterThan(0);
        JsonNode archiveCompare = getData("/api/system/audit/workbench/reports/compare?leftId="
                + archiveId + "&rightId=" + archiveId2, auditToken);
        assertThat(archiveCompare.path("left").path("id").asLong()).isEqualTo(archiveId);
        assertThat(archiveCompare.path("right").path("id").asLong()).isEqualTo(archiveId2);
        assertThat(archiveCompare.path("right").path("totalCount").asLong())
                .isLessThanOrEqualTo(archiveCompare.path("left").path("totalCount").asLong());
        assertThat(archiveCompare.path("modules").path("increases").isArray()).isTrue();
        assertThat(archiveCompare.path("note").asText()).contains("对照（右）");
        assertThat(getStatus("/api/system/audit/workbench/reports/compare?leftId=" + archiveId
                + "&rightId=" + archiveId2, sysToken)).isEqualTo(403);

        JsonNode objects = getData("/api/system/audit/workbench/objects", auditToken);
        assertThat(objects.path("rangeLabel").asText()).contains("至");
        assertThat(objects.path("objects").isArray()).isTrue();
        assertThat(objects.path("note").asText()).contains("TOP");

        JsonNode compare = getData("/api/system/audit/workbench/compare", auditToken);
        assertThat(compare.path("rangeLabel").asText()).contains("至");
        assertThat(compare.path("previousRangeLabel").asText()).contains("至");
        assertThat(compare.path("modules").path("increases").isArray()).isTrue();
        assertThat(compare.path("modules").path("decreases").isArray()).isTrue();
        assertThat(compare.path("operators").path("increases").isArray()).isTrue();
        assertThat(compare.path("note").asText()).contains("等长前移");
        assertThat(compare.path("modules").path("label").asText()).isEqualTo("模块");

        JsonNode operatorBaseline = getData("/api/system/audit/workbench/operator-baseline", auditToken);
        assertThat(operatorBaseline.path("rangeLabel").asText()).contains("至");
        assertThat(operatorBaseline.path("baseline").path("total").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(operatorBaseline.path("operators").isArray()).isTrue();
        assertThat(operatorBaseline.path("candidateCount").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(operatorBaseline.path("note").asText()).contains("基线").contains("偏离分");
        if (operatorBaseline.path("operators").size() > 0) {
            JsonNode firstBaseline = operatorBaseline.path("operators").get(0);
            assertThat(firstBaseline.path("username").asText()).isNotBlank();
            assertThat(firstBaseline.path("deviationLevel").asText()).isIn("high", "medium", "low");
            assertThat(firstBaseline.path("deviationScore").asInt()).isBetween(0, 100);
            assertThat(firstBaseline.path("topHours").isArray()).isTrue();
            assertThat(firstBaseline.path("reasons").isArray()).isTrue();
            assertThat(firstBaseline.path("advice").asText()).isNotBlank();
        }

        JsonNode objectRisk = getData("/api/system/audit/workbench/object-risk", auditToken);
        assertThat(objectRisk.path("rangeLabel").asText()).contains("至");
        assertThat(objectRisk.path("objects").isArray()).isTrue();
        assertThat(objectRisk.path("candidateCount").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(objectRisk.path("note").asText()).contains("风险分");
        if (objectRisk.path("objects").size() > 0) {
            JsonNode firstRisk = objectRisk.path("objects").get(0);
            assertThat(firstRisk.path("riskLevel").asText()).isIn("high", "medium", "low");
            assertThat(firstRisk.path("riskScore").asInt()).isBetween(0, 100);
            assertThat(firstRisk.path("reasons").isArray()).isTrue();
            assertThat(firstRisk.path("advice").asText()).isNotBlank();
            assertThat(firstRisk.path("disposalStatusLabel").asText()).isNotBlank();
        }

        String disposalTarget = "sys_role#integration-" + System.currentTimeMillis();
        MvcResult savedDisposal = mockMvc.perform(post("/api/system/audit/workbench/disposals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"module\":\"用户授权\",\"target\":\"" + disposalTarget + "\","
                                + "\"status\":\"CONFIRMED\",\"remark\":\"集成测试处置\"}")
                        .header("Authorization", "Bearer " + auditToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode disposal = objectMapper.readTree(
                savedDisposal.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        assertThat(disposal.path("statusLabel").asText()).isEqualTo("已核查");
        assertThat(disposal.path("objectLabel").asText()).isEqualTo("用户授权 · " + disposalTarget);
        assertThat(disposal.path("handler").asText()).isEqualTo("auditadmin");
        long disposalId = disposal.path("id").asLong();

        JsonNode disposalList = getData("/api/system/audit/workbench/disposals", auditToken);
        assertThat(disposalList.isArray()).isTrue();
        assertThat(disposalList.findValuesAsText("target")).contains(disposalTarget);
        assertThat(getStatus("/api/system/audit/workbench/disposals", sysToken)).isEqualTo(403);

        JsonNode sla = getData("/api/system/audit/workbench/disposals/sla?slaHours=24", auditToken);
        assertThat(sla.path("slaHours").asInt()).isEqualTo(24);
        assertThat(sla.path("total").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(sla.path("closedCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(sla.path("confirmedCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(sla.path("avgCloseHours").isNumber()).isTrue();
        assertThat(sla.path("handlers").isArray()).isTrue();
        assertThat(sla.path("note").asText()).contains("闭环");
        assertThat(getStatus("/api/system/audit/workbench/disposals/sla", sysToken)).isEqualTo(403);

        mockMvc.perform(delete("/api/system/audit/workbench/disposals/" + disposalId)
                        .header("Authorization", "Bearer " + auditToken))
                .andExpect(status().isOk());

        JsonNode attention = getData("/api/system/audit/workbench/attention", auditToken);
        assertThat(attention.path("items")).hasSize(6);
        assertThat(attention.path("hitCount").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(attention.path("note").asText()).contains("命中");
        assertThat(attention.path("items").get(0).path("action").asText()).isNotBlank();

        String viewName = "集成视图-" + System.currentTimeMillis();
        MvcResult created = mockMvc.perform(post("/api/system/audit/workbench/views")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + viewName + "\",\"module\":\"用户管理\","
                                + "\"result\":\"FAIL\",\"defaultView\":true}")
                        .header("Authorization", "Bearer " + auditToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode createdView = objectMapper.readTree(
                created.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        assertThat(createdView.path("name").asText()).isEqualTo(viewName);
        assertThat(createdView.path("defaultView").asBoolean()).isTrue();
        assertThat(createdView.path("conditionText").asText()).contains("用户管理").contains("失败");
        long viewId = createdView.path("id").asLong();

        JsonNode views = getData("/api/system/audit/workbench/views", auditToken);
        assertThat(views.isArray()).isTrue();
        assertThat(views.findValuesAsText("name")).contains(viewName);
        assertThat(getStatus("/api/system/audit/workbench/views", sysToken)).isEqualTo(403);

        mockMvc.perform(delete("/api/system/audit/workbench/views/" + viewId)
                        .header("Authorization", "Bearer " + auditToken))
                .andExpect(status().isOk());
        if (objects.path("objects").size() > 0) {
            JsonNode firstObject = objects.path("objects").get(0);
            MvcResult objectResult = mockMvc.perform(get("/api/system/audit/workbench/object")
                            .param("module", firstObject.path("module").asText())
                            .param("target", firstObject.path("target").asText())
                            .header("Authorization", "Bearer " + auditToken))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode objectDetail = objectMapper.readTree(
                    objectResult.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
            assertThat(objectDetail.path("module").asText()).isEqualTo(firstObject.path("module").asText());
            assertThat(objectDetail.path("total").asLong()).isGreaterThan(0);
            assertThat(objectDetail.path("events").isArray()).isTrue();
            assertThat(objectDetail.path("note").asText()).isNotBlank();
        }

        JsonNode logs = getData("/api/system/logs/audit?pageNum=1&pageSize=1", auditToken);
        if (logs.path("total").asLong() > 0) {
            long logId = logs.path("records").get(0).path("id").asLong();
            JsonNode detail = getData("/api/system/audit/workbench/log/" + logId, auditToken);
            assertThat(detail.path("id").asLong()).isEqualTo(logId);
            assertThat(detail.path("hash").asText()).isNotBlank();
            assertThat(detail.path("status").asText()).isIn("PASS", "FAIL");
            assertThat(detail.path("note").asText()).contains("链式关系");
        }

        MvcResult export = mockMvc.perform(get("/api/system/audit/workbench/export")
                        .param("scope", "FAIL")
                        .header("Authorization", "Bearer " + auditToken))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(export.getResponse().getContentType()).contains("text/csv");
        String csvText = new String(export.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(csvText).contains("日志ID,操作时间,操作人");
        assertThat(csvText).contains("导出范围,仅失败");

        JsonNode exports = getData("/api/system/audit/workbench/exports", auditToken);
        assertThat(exports.isArray()).isTrue();
        assertThat(exports.size()).isGreaterThan(0);
        JsonNode latestExport = exports.get(0);
        assertThat(latestExport.path("scope").asText()).isEqualTo("FAIL");
        assertThat(latestExport.path("scopeLabel").asText()).isEqualTo("仅失败");
        assertThat(latestExport.path("fileName").asText()).contains("仅失败");
        assertThat(latestExport.path("conditionText").asText()).contains("结果 失败");
        assertThat(latestExport.path("rowCount").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(getStatus("/api/system/audit/workbench/exports", sysToken)).isEqualTo(403);

        JsonNode hourLogs = getData("/api/system/logs/audit?pageNum=1&pageSize=5&hour=10", auditToken);
        assertThat(hourLogs.path("records").isArray()).isTrue();
        for (JsonNode record : hourLogs.path("records")) {
            assertThat(record.path("createTime").asText().replace(' ', 'T')).contains("T10:");
        }

        MvcResult hourExport = mockMvc.perform(get("/api/system/audit/workbench/export")
                        .param("hour", "10")
                        .header("Authorization", "Bearer " + auditToken))
                .andExpect(status().isOk())
                .andReturn();
        String hourCsv = new String(hourExport.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(hourCsv).contains("时段=10:00");

        JsonNode integrity = getData("/api/system/audit/workbench/integrity", auditToken);
        assertThat(integrity.path("status").asText()).isIn("PASS", "FAIL");
        assertThat(integrity.path("checked").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(integrity.path("note").asText()).isNotBlank();
        assertThat(integrity.path("breaks").isArray()).isTrue();
        assertThat(integrity.path("breakTruncated").asBoolean()).isFalse();

        MvcResult breakExport = mockMvc.perform(get("/api/system/audit/workbench/integrity/export")
                        .header("Authorization", "Bearer " + auditToken))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(breakExport.getResponse().getContentType()).contains("text/csv");
        String breakCsv = new String(breakExport.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(breakCsv).contains("日志ID,操作时间,操作人,模块,动作,操作对象,结果,断点类型");
        assertThat(breakCsv).contains("校验状态");
        assertThat(getStatus("/api/system/audit/workbench/integrity/export", sysToken)).isEqualTo(403);

        MvcResult snapshot = mockMvc.perform(post("/api/system/audit/workbench/integrity/snapshots")
                        .header("Authorization", "Bearer " + auditToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode snapshotData = objectMapper.readTree(
                snapshot.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        assertThat(snapshotData.path("id").asLong()).isPositive();
        assertThat(snapshotData.path("status").asText()).isIn("PASS", "FAIL");
        assertThat(snapshotData.path("checkedAt").asText()).isNotBlank();
        assertThat(snapshotData.path("operator").asText()).isEqualTo("auditadmin");
        assertThat(snapshotData.path("breakIds").isArray()).isTrue();

        JsonNode trend = getData("/api/system/audit/workbench/integrity/snapshots?limit=5", auditToken);
        assertThat(trend.path("snapshots").isArray()).isTrue();
        assertThat(trend.path("snapshots").size()).isGreaterThanOrEqualTo(1);
        assertThat(trend.path("latestStatus").asText()).isIn("PASS", "FAIL");
        assertThat(trend.path("passCount").asLong() + trend.path("failCount").asLong())
                .isEqualTo(trend.path("snapshots").size());
        assertThat(trend.path("note").asText()).contains("仅");

        assertThat(getStatus("/api/system/audit/workbench/integrity/snapshots", sysToken)).isEqualTo(403);
        mockMvc.perform(post("/api/system/audit/workbench/integrity/snapshots")
                        .header("Authorization", "Bearer " + sysToken))
                .andExpect(status().isForbidden());

        String ruleName = "集成规则-" + System.currentTimeMillis();
        MvcResult savedRule = mockMvc.perform(post("/api/system/audit/workbench/rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + ruleName + "\",\"metric\":\"FAIL_RATE\","
                                + "\"comparator\":\"GTE\",\"threshold\":0}")
                        .header("Authorization", "Bearer " + auditToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rule = objectMapper.readTree(
                savedRule.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        long ruleId = rule.path("id").asLong();
        assertThat(ruleId).isPositive();
        assertThat(rule.path("conditionText").asText()).contains("失败率(%)");
        assertThat(rule.path("enabled").asBoolean()).isTrue();

        JsonNode ruleList = getData("/api/system/audit/workbench/rules", auditToken);
        assertThat(ruleList.isArray()).isTrue();
        assertThat(ruleList.findValuesAsText("name")).contains(ruleName);

        JsonNode ruleEval = getData("/api/system/audit/workbench/rules/evaluate", auditToken);
        assertThat(ruleEval.path("hits").isArray()).isTrue();
        assertThat(ruleEval.path("evaluatedCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(ruleEval.path("hitCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(ruleEval.path("note").asText()).contains("仅提示");

        MvcResult followUp = mockMvc.perform(post("/api/system/audit/workbench/rules/" + ruleId + "/follow-up")
                        .header("Authorization", "Bearer " + auditToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode followDisposal = objectMapper.readTree(
                followUp.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        assertThat(followDisposal.path("statusLabel").asText()).isEqualTo("待跟进");
        assertThat(followDisposal.path("target").asText()).isEqualTo("sys_audit_rule#" + ruleId);
        assertThat(followDisposal.path("remark").asText()).contains("规则命中");
        long followDisposalId = followDisposal.path("id").asLong();
        mockMvc.perform(delete("/api/system/audit/workbench/disposals/" + followDisposalId)
                        .header("Authorization", "Bearer " + auditToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/system/audit/workbench/rules/" + ruleId + "/follow-up")
                        .header("Authorization", "Bearer " + sysToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/system/audit/workbench/rules/" + ruleId)
                        .header("Authorization", "Bearer " + auditToken))
                .andExpect(status().isOk());
        assertThat(getStatus("/api/system/audit/workbench/rules", sysToken)).isEqualTo(403);
        mockMvc.perform(post("/api/system/audit/workbench/rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"metric\":\"TOTAL\",\"comparator\":\"GTE\",\"threshold\":1}")
                        .header("Authorization", "Bearer " + sysToken))
                .andExpect(status().isForbidden());

        List<String> auditMenus = menuPaths(getData("/api/auth/menus", auditToken));
        assertThat(auditMenus).contains("/system/audit/workbench");
        assertThat(menuPaths(getData("/api/auth/menus", sysToken))).doesNotContain("/system/audit/workbench");

        assertThat(getStatus("/api/system/audit/workbench/analysis", sysToken)).isEqualTo(403);
        assertThat(getStatus("/api/system/audit/workbench/anomalies", sysToken)).isEqualTo(403);
        assertThat(getStatus("/api/system/audit/workbench/export", sysToken)).isEqualTo(403);
        assertThat(getStatus("/api/system/audit/workbench/login-check?username=auditadmin", sysToken)).isEqualTo(403);
        assertThat(getStatus("/api/system/audit/workbench/timeline?username=auditadmin", sysToken)).isEqualTo(403);
        assertThat(getStatus("/api/system/audit/workbench/report", sysToken)).isEqualTo(403);
        assertThat(getStatus("/api/system/audit/workbench/objects", sysToken)).isEqualTo(403);
        assertThat(getStatus("/api/system/audit/workbench/object-risk", sysToken)).isEqualTo(403);
        assertThat(getStatus("/api/system/audit/workbench/compare", sysToken)).isEqualTo(403);
        assertThat(getStatus("/api/system/audit/workbench/operator-baseline", sysToken)).isEqualTo(403);
        assertThat(getStatus("/api/system/audit/workbench/attention", sysToken)).isEqualTo(403);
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

    private int getStatus(String url, String token) throws Exception {
        return mockMvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getStatus();
    }

    private JsonNode getData(String url, String token) throws Exception {
        MvcResult result = mockMvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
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

    private void disableCaptcha() throws Exception {
        try (Connection connection = DriverManager.getConnection(
                BASE_URL + "debt_audit_it?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
                DB_USER, DB_PASSWORD);
             var statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE sys_security_policy SET captcha_enabled = 0 WHERE current_flag = 1");
        }
    }
}
