package cn.com.css.biz.service;

import cn.com.css.biz.entity.BizAuditReport;
import cn.com.css.biz.entity.BizAuditReportItem;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizTask;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReportHtmlRendererTest {

    @Test
    @DisplayName("初稿按模板占位渲染五章正文并加水印，不含签章")
    void shouldRenderDraftWithWatermark() {
        BizAuditReport report = report(BizAuditReport.STATUS_DRAFT, "PASS");
        BizProject project = project();
        List<BizAuditReportItem> items = List.of(item(1, "PASS", null));

        String html = ReportHtmlRenderer.render(report, project, task(), items, template());

        assertThat(html).contains("一、项目基本情况", "二、审核结论", "三、审核明细", "四、处理建议", "五、追溯与留痕");
        assertThat(html).contains("RPT-2026-0301").contains("城东产业园区基础设施建设项目").contains("城东开发区管委会");
        assertThat(html).contains("初稿 · 仅供复核");
        assertThat(html).contains("AI 初审建议结论（尚未经人工逐项复核确认）");
        assertThat(html).doesNotContain("经人工逐项复核确认，本项目审核结论为");
        assertThat(html).doesNotContain("stamp");
        assertThat(html).doesNotContain("确认意见");
    }

    @Test
    @DisplayName("终稿追加确认意见列，未接入签章时明确标注摘要留痕")
    void shouldRenderFinalWithStampAndConfirmColumns() {
        BizAuditReport report = report(BizAuditReport.STATUS_FINAL, "FAIL");
        report.setFinalizedName("张复核");
        report.setFinalizedTime(LocalDateTime.of(2026, 11, 10, 17, 0));
        List<BizAuditReportItem> items = List.of(item(1, "FAIL", "材料缺失，退回补充"));

        String html = ReportHtmlRenderer.render(report, project(), task(), items, template());

        assertThat(html).contains("内部审核 · 不得外传").contains("电子签章：未接入电子签章服务");
        assertThat(html).contains("经人工逐项复核确认，本项目审核结论为");
        assertThat(html).doesNotContain("AI 初审建议结论（尚未经人工逐项复核确认）");
        assertThat(html).doesNotContain("审核专用章");
        assertThat(html).contains("确认意见").contains("材料缺失，退回补充");
        assertThat(html).contains("张复核");
    }

    @Test
    @DisplayName("CA 签章完成后正文写入签章流水号与摘要")
    void shouldRenderCaSignature() {
        BizAuditReport report = report(BizAuditReport.STATUS_FINAL, "PASS");
        report.setFinalizedName("张复核");
        report.setFinalizedTime(LocalDateTime.of(2026, 11, 10, 17, 0));
        ReportHtmlRenderer.SignInfo sign = new ReportHtmlRenderer.SignInfo(
                "CA", "SIGN-20261110-001", "财政评审中心", "2026-11-10 17:05", "a1b2c3");

        String html = ReportHtmlRenderer.render(report, project(), task(),
                List.of(item(1, "PASS", null)), template(), sign);

        assertThat(html).contains("电子签章：SIGN-20261110-001").contains("财政评审中心")
                .contains("正文摘要（SM3）：a1b2c3").contains("class=\"stamp\"");
    }

    @Test
    @DisplayName("模板缺失时退回内置五章制式正文")
    void shouldFallbackToDefaultTemplate() {
        String html = ReportHtmlRenderer.render(report(BizAuditReport.STATUS_DRAFT, "PASS"),
                project(), task(), List.of(item(1, "PASS", null)), null);

        assertThat(html).contains("一、项目基本情况").contains("三、审核明细");
        assertThat(html).contains("城东产业园区基础设施建设项目");
        assertThat(html).contains("20 年（含建设期 2 年）");
        assertThat(html).doesNotContain("100 年");
    }

    @Test
    @DisplayName("模板中的占位标签与文本占位均被替换")
    void shouldReplaceFieldPlaceholders() {
        String template = "<h2>一、项目基本情况</h2><p>{{PROJECT_NAME}}</p>"
                + "<p><span class=\"te-ph\" data-field=\"REPORT_NO\">报告编号</span></p>"
                + "<p><span data-field=\"CONCLUSION\"></span></p>"
                + "<span data-field=\"ITEMS_TABLE\"></span>";

        String html = ReportHtmlRenderer.render(report(BizAuditReport.STATUS_DRAFT, "PASS"),
                project(), task(), List.of(item(1, "PASS", null)), template);

        assertThat(html).contains("城东产业园区基础设施建设项目").contains("RPT-2026-0301");
        assertThat(html).doesNotContain("{{PROJECT_NAME}}").doesNotContain("data-field=\"REPORT_NO\"");
        assertThat(html).contains(">通过<");
    }

    @Test
    @DisplayName("项目字段中的特殊字符做 HTML 转义")
    void shouldEscapeHtml() {
        BizAuditReport report = report(BizAuditReport.STATUS_DRAFT, "PASS");
        report.setProjectName("片区<script>alert(1)</script>工程");

        String html = ReportHtmlRenderer.render(report, project(), task(),
                List.of(item(1, "PASS", null)), template());

        assertThat(html).doesNotContain("<script>").contains("&lt;script&gt;");
    }

    private String template() {
        return "<h1>专项债券项目发行审核报告</h1>"
                + "<p>报告编号：<span data-field=\"REPORT_NO\"></span></p>"
                + "<h2>一、项目基本情况</h2><span data-field=\"PROJECT_TABLE\"></span>"
                + "<h2>二、审核结论</h2><span data-field=\"CONCLUSION_BLOCK\"></span>"
                + "<h2>三、审核明细</h2><span data-field=\"ITEMS_TABLE\"></span>"
                + "<h2>四、处理建议</h2><span data-field=\"SUGGESTION_BLOCK\"></span>"
                + "<h2>五、追溯与留痕</h2><span data-field=\"TRACE_BLOCK\"></span>"
                + "<span data-field=\"SIGN_BLOCK\"></span>";
    }

    private BizAuditReport report(String status, String conclusion) {
        BizAuditReport report = new BizAuditReport();
        report.setReportNo("RPT-2026-0301");
        report.setProjectName("城东产业园区基础设施建设项目");
        report.setProjectCode("CZB-2026-0301");
        report.setBatchName("2026 年第二批次");
        report.setConclusion(conclusion);
        report.setRiskLevel("LOW");
        report.setStatus(status);
        report.setGeneratedName("系统生成");
        report.setGeneratedTime(LocalDateTime.of(2026, 11, 12, 17, 0));
        return report;
    }

    private BizProject project() {
        BizProject project = new BizProject();
        project.setProjectCode("CZB-2026-0301");
        project.setProjectName("城东产业园区基础设施建设项目");
        project.setUnit("城东开发区管委会");
        project.setRegion("城东区");
        project.setProjectType("产业园区");
        project.setApplyAmount(new BigDecimal("28500"));
        project.setMaterialCompleteness(100);
        project.setBondTerm("20 年（含建设期 2 年）");
        return project;
    }

    private BizTask task() {
        BizTask task = new BizTask();
        task.setName("2026 年第二批次智能审核任务");
        return task;
    }

    private BizAuditReportItem item(int sort, String aiConclusion, String confirmOpinion) {
        BizAuditReportItem item = new BizAuditReportItem();
        item.setSort(sort);
        item.setDim("文本内一致性核验");
        item.setRuleCode("R-2026-062");
        item.setRuleDesc("一案两书关键要素同文一致性");
        item.setAiConclusion(aiConclusion);
        item.setAiBasis("经比对，关键要素取值一致。");
        item.setConfirmConclusion(aiConclusion);
        item.setConfirmOpinion(confirmOpinion);
        item.setConfirmed(1);
        item.setRiskLevel("LOW");
        return item;
    }
}
