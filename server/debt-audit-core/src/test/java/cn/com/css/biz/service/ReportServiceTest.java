package cn.com.css.biz.service;

import cn.com.css.auth.LoginUser;
import cn.com.css.biz.service.impl.ReportServiceImpl;
import cn.com.css.biz.dto.ReportMarkCaseRequest;
import cn.com.css.biz.service.impl.ReportServiceImpl;
import cn.com.css.biz.dto.ReportVO;
import cn.com.css.biz.entity.BizAuditReport;
import cn.com.css.biz.entity.BizAuditReportItem;
import cn.com.css.biz.entity.BizAuditReportPdf;
import cn.com.css.biz.entity.BizKbChunk;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizReportTemplate;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.entity.BizTaskRunProjectItem;
import cn.com.css.biz.mapper.BizAuditReportItemMapper;
import cn.com.css.biz.mapper.BizAuditReportMapper;
import cn.com.css.biz.mapper.BizAuditReportPdfMapper;
import cn.com.css.biz.mapper.BizKbChunkMapper;
import cn.com.css.biz.mapper.BizKbDocMapper;
import cn.com.css.biz.mapper.BizKbLibMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizReportAnnotationMapper;
import cn.com.css.biz.mapper.BizReportTemplateMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectItemMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.common.crypto.Sm3Util;
import cn.com.css.common.exception.BizException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock
    private BizAuditReportMapper reportMapper;
    @Mock
    private BizAuditReportItemMapper reportItemMapper;
    @Mock
    private BizAuditReportPdfMapper reportPdfMapper;
    @Mock
    private BizReportAnnotationMapper annotationMapper;
    @Mock
    private BizReportTemplateMapper templateMapper;
    @Mock
    private BizTaskRunProjectMapper runProjectMapper;
    @Mock
    private BizTaskRunProjectItemMapper runItemMapper;
    @Mock
    private BizTaskMapper taskMapper;
    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private BizKbLibMapper kbLibMapper;
    @Mock
    private BizKbDocMapper kbDocMapper;
    @Mock
    private BizKbChunkMapper kbChunkMapper;
    @Mock
    private ReportPdfRenderer pdfRenderer;
    @Mock
    private ReportSignService signService;

    private ReportService service;

    @BeforeEach
    void setUp() {
        service = new ReportServiceImpl(reportMapper, reportItemMapper, reportPdfMapper, annotationMapper,
                templateMapper, runProjectMapper, runItemMapper, taskMapper, projectMapper, kbLibMapper,
                kbDocMapper, kbChunkMapper, pdfRenderer, signService, new ObjectMapper());
        LoginUser user = new LoginUser(9L, "auditor", "张复核", 2L, List.of("AUDIT_ADMIN"), List.of());
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
        lenient().when(pdfRenderer.render(any(), any()))
                .thenReturn("%PDF-1.4\nreport".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        lenient().when(signService.sign(any(), any(), any(), any()))
                .thenReturn(new ReportSignService.SignResult(BizAuditReportPdf.SIGN_HASH, null, null,
                        LocalDateTime.of(2026, 11, 12, 17, 0), "content-sm3", null));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("按复核项目预览时不存在报告则返回明确业务异常")
    void shouldRejectMissingReportByRunProject() {
        when(reportMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.detailByRunProjectId(31L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("尚未生成审核报告");
    }

    @Test
    @DisplayName("审核完成生成初稿：写入项目信息、审核明细与初稿水印")
    void shouldGenerateDraft() {
        BizTaskRunProject row = runningProject("PASS");
        when(runProjectMapper.selectById(31L)).thenReturn(row);
        when(reportMapper.selectList(any())).thenReturn(List.of());
        when(reportMapper.countByReportNo(any())).thenReturn(0);
        when(projectMapper.selectById(2L)).thenReturn(project());
        when(taskMapper.selectById(5L)).thenReturn(task());
        when(templateMapper.selectList(any())).thenReturn(List.of(template()));
        when(templateMapper.selectById(7L)).thenReturn(template());
        when(runItemMapper.selectByRunProject(31L)).thenReturn(List.of(runItem()));

        ReportVO vo = service.generateDraft(31L);

        ArgumentCaptor<BizAuditReport> captor = ArgumentCaptor.forClass(BizAuditReport.class);
        verify(reportMapper).insert(captor.capture());
        BizAuditReport saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(BizAuditReport.STATUS_DRAFT);
        assertThat(saved.getReportNo()).isEqualTo("RPT-2026-0301");
        assertThat(saved.getConclusion()).isEqualTo("PASS");
        assertThat(saved.getTemplateVersion()).isEqualTo("V1.1");
        assertThat(saved.getWatermark()).isEqualTo(BizAuditReport.WATERMARK_DRAFT);
        assertThat(saved.getContentHtml()).contains("一、项目基本情况", "初稿 · 仅供复核");
        verify(reportItemMapper).insert(any(BizAuditReportItem.class));
        assertThat(vo.getStatus()).isEqualTo(BizAuditReport.STATUS_DRAFT);
    }

    @Test
    @DisplayName("终稿与已归档报告锁定，不再随执行结果重新生成")
    void shouldKeepLockedReport() {
        BizAuditReport locked = report(BizAuditReport.STATUS_FINAL);
        when(runProjectMapper.selectById(31L)).thenReturn(runningProject("FAIL"));
        when(reportMapper.selectList(any())).thenReturn(List.of(locked));

        ReportVO vo = service.generateDraft(31L);

        assertThat(vo.getStatus()).isEqualTo(BizAuditReport.STATUS_FINAL);
        verify(reportMapper, never()).insert(any(BizAuditReport.class));
        verify(reportItemMapper, never()).delete(any());
    }

    @Test
    @DisplayName("复核提交后生成终稿：写入签章留痕、水印、终稿确认人与 PDF 摘要")
    void shouldGenerateFinal() {
        BizTaskRunProject row = runningProject("FAIL");
        row.setReviewStatus(BizTaskRunProject.REVIEW_DONE);
        row.setReviewResult("FAIL");
        row.setReviewOpinion("材料缺失，退回补充");
        row.setRiskLevel("HIGH");
        BizAuditReport draft = report(BizAuditReport.STATUS_DRAFT);
        draft.setContentJson("{\"reportNo\":\"RPT-2026-0301\"}");
        when(runProjectMapper.selectById(31L)).thenReturn(row);
        when(reportMapper.selectList(any())).thenReturn(List.of(draft));
        when(projectMapper.selectById(2L)).thenReturn(project());
        when(taskMapper.selectById(5L)).thenReturn(task());
        when(templateMapper.selectById(7L)).thenReturn(template());
        when(runItemMapper.selectByRunProject(31L)).thenReturn(List.of(runItem()));
        when(reportItemMapper.selectByReport(1L)).thenReturn(List.of(item()));

        ReportVO vo = service.generateFinal(31L);

        ArgumentCaptor<BizAuditReport> captor = ArgumentCaptor.forClass(BizAuditReport.class);
        verify(reportMapper, org.mockito.Mockito.times(3)).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(BizAuditReport.STATUS_FINAL);
        assertThat(captor.getValue().getWatermark()).isEqualTo(BizAuditReport.WATERMARK_FINAL);
        assertThat(captor.getValue().getFinalizedName()).isEqualTo("张复核");
        assertThat(captor.getValue().getContentHtml()).contains("未接入电子签章服务", "材料缺失，退回补充");

        ArgumentCaptor<BizAuditReportPdf> pdfCaptor = ArgumentCaptor.forClass(BizAuditReportPdf.class);
        verify(reportPdfMapper).insert(pdfCaptor.capture());
        BizAuditReportPdf saved = pdfCaptor.getValue();
        assertThat(saved.getReportId()).isEqualTo(1L);
        assertThat(saved.getSignMode()).isEqualTo(BizAuditReportPdf.SIGN_HASH);
        assertThat(saved.getPdfSm3()).isEqualTo(Sm3Util.hex(saved.getPdfContent()));
        assertThat(saved.getPdfSize()).isEqualTo(saved.getPdfContent().length);
        assertThat(vo.getStatus()).isEqualTo(BizAuditReport.STATUS_FINAL);
    }

    @Test
    @DisplayName("仅终稿报告可以归档")
    void shouldRejectArchiveDraft() {
        when(reportMapper.selectById(1L)).thenReturn(report(BizAuditReport.STATUS_DRAFT));

        assertThatThrownBy(() -> service.archive(1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅终稿报告可归档");
        verify(reportMapper, never()).updateById(any(BizAuditReport.class));
    }

    @Test
    @DisplayName("归档终稿后状态锁定为已归档并记录归档人")
    void shouldArchiveFinal() {
        when(reportMapper.selectById(1L)).thenReturn(report(BizAuditReport.STATUS_FINAL));

        ReportVO vo = service.archive(1L);

        ArgumentCaptor<BizAuditReport> captor = ArgumentCaptor.forClass(BizAuditReport.class);
        verify(reportMapper, org.mockito.Mockito.atLeastOnce()).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(BizAuditReport.STATUS_ARCHIVED);
        assertThat(captor.getValue().getArchivedName()).isEqualTo("张复核");
        assertThat(vo.getStatus()).isEqualTo(BizAuditReport.STATUS_ARCHIVED);
    }

    @Test
    @DisplayName("初稿不可标记典型案例")
    void shouldRejectCaseMarkDraft() {
        when(reportMapper.selectById(1L)).thenReturn(report(BizAuditReport.STATUS_DRAFT));

        assertThatThrownBy(() -> service.markCase(1L, caseRequest()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("初稿报告不可标记典型案例");
    }

    @Test
    @DisplayName("未归档终稿不可标记典型案例")
    void shouldRejectCaseMarkFinal() {
        when(reportMapper.selectById(1L)).thenReturn(report(BizAuditReport.STATUS_FINAL));

        assertThatThrownBy(() -> service.markCase(1L, caseRequest()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("需归档后才可标记");
    }

    @Test
    @DisplayName("脱敏配置为空时拒绝标记典型案例")
    void shouldRejectCaseMarkWithoutMask() {
        when(reportMapper.selectById(1L)).thenReturn(report(BizAuditReport.STATUS_ARCHIVED));
        ReportMarkCaseRequest request = caseRequest();
        request.setMaskCodes(List.of());

        assertThatThrownBy(() -> service.markCase(1L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("至少选择一项脱敏配置");
        verify(kbDocMapper, never()).insert(any(BizKbDoc.class));
    }

    @Test
    @DisplayName("已归档报告标记案例：先脱敏再写入案例库并回写报告")
    void shouldMarkCaseAndSinkToKb() {
        when(reportMapper.selectById(1L)).thenReturn(report(BizAuditReport.STATUS_ARCHIVED));
        when(reportItemMapper.selectByReport(1L)).thenReturn(List.of(item()));
        BizKbLib lib = new BizKbLib();
        lib.setId(8L);
        lib.setName("典型案例库");
        lib.setType("案例");
        lib.setFileCount(12);
        lib.setChunkCount(480);
        when(kbLibMapper.selectList(any())).thenReturn(List.of(lib));

        ReportVO vo = service.markCase(1L, caseRequest());

        ArgumentCaptor<BizKbDoc> docCaptor = ArgumentCaptor.forClass(BizKbDoc.class);
        verify(kbDocMapper).insert(docCaptor.capture());
        assertThat(docCaptor.getValue().getLibId()).isEqualTo(8L);
        assertThat(docCaptor.getValue().getStatus()).isEqualTo(BizKbDoc.STATUS_INDEXED);

        ArgumentCaptor<BizKbChunk> chunkCaptor = ArgumentCaptor.forClass(BizKbChunk.class);
        verify(kbChunkMapper).insert(chunkCaptor.capture());
        assertThat(chunkCaptor.getValue().getContent()).doesNotContain("城东产业园区基础设施建设项目");
        assertThat(chunkCaptor.getValue().getContent()).contains("某市");

        ArgumentCaptor<BizAuditReport> captor = ArgumentCaptor.forClass(BizAuditReport.class);
        verify(reportMapper).updateById(captor.capture());
        assertThat(captor.getValue().getCaseFlag()).isEqualTo(1);
        assertThat(captor.getValue().getCaseKbCode()).isEqualTo("KB-0008");
        assertThat(captor.getValue().getCaseMaskJson()).contains("PROJ");
        assertThat(vo.getCaseTitle()).isEqualTo("投资口径偏差的人工复核路径");
    }

    @Test
    @DisplayName("终稿下载返回固化 PDF，校验 SM3 并累计导出次数")
    void shouldDownloadFrozenPdf() {
        BizAuditReport report = report(BizAuditReport.STATUS_FINAL);
        byte[] pdf = "%PDF-1.4\nfrozen".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(reportMapper.selectById(1L)).thenReturn(report);
        when(reportItemMapper.selectByReport(1L)).thenReturn(List.of(item()));
        when(reportPdfMapper.selectList(any())).thenReturn(List.of(storedPdf(pdf, Sm3Util.hex(pdf))));

        byte[] result = service.download(1L);

        assertThat(result).isEqualTo(pdf);
        verify(reportPdfMapper).markExported(1L);
        verify(pdfRenderer, never()).render(any(), any());
        assertThat(service.downloadFileName(1L)).endsWith("-项目审核报告.pdf");
    }

    @Test
    @DisplayName("PDF 文件摘要不一致时拒绝下载并提示可能被篡改")
    void shouldRejectTamperedPdf() {
        BizAuditReport report = report(BizAuditReport.STATUS_ARCHIVED);
        byte[] pdf = "%PDF-1.4\ntampered".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(reportMapper.selectById(1L)).thenReturn(report);
        when(reportItemMapper.selectByReport(1L)).thenReturn(List.of());
        when(reportPdfMapper.selectList(any())).thenReturn(List.of(storedPdf(pdf, "deadbeef")));

        assertThatThrownBy(() -> service.download(1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("摘要校验失败");
        verify(reportPdfMapper, never()).markExported(1L);
    }

    @Test
    @DisplayName("初稿下载按当前正文实时生成 PDF，不固化签章文件")
    void shouldRenderDraftPdfOnDemand() {
        BizAuditReport report = report(BizAuditReport.STATUS_DRAFT);
        report.setContentHtml("<div class=\"paper\"><p>初稿正文</p></div>");
        when(reportMapper.selectById(1L)).thenReturn(report);
        when(reportItemMapper.selectByReport(1L)).thenReturn(List.of());
        when(reportPdfMapper.selectList(any())).thenReturn(List.of());

        byte[] result = service.download(1L);

        assertThat(result).startsWith("%PDF".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        verify(reportPdfMapper).markExported(1L);
        verify(reportPdfMapper, never()).insert(any(BizAuditReportPdf.class));
        verify(signService, never()).sign(any(), any(), any(), any());
    }

    private BizAuditReportPdf storedPdf(byte[] pdf, String sm3) {
        BizAuditReportPdf row = new BizAuditReportPdf();
        row.setReportId(1L);
        row.setPdfContent(pdf);
        row.setPdfSm3(sm3);
        row.setSignMode(BizAuditReportPdf.SIGN_HASH);
        return row;
    }

    private ReportMarkCaseRequest caseRequest() {
        ReportMarkCaseRequest request = new ReportMarkCaseRequest();
        request.setCaseTitle("投资口径偏差的人工复核路径");
        request.setMaskCodes(List.of("PROJ", "ORG", "AMT"));
        return request;
    }

    private BizAuditReport report(String status) {
        BizAuditReport report = new BizAuditReport();
        report.setId(1L);
        report.setReportNo("RPT-2026-0301");
        report.setProjectId(2L);
        report.setProjectCode("CZB-2026-0301");
        report.setProjectName("城东产业园区基础设施建设项目");
        report.setTaskId(5L);
        report.setTaskName("第二批次智能审核任务");
        report.setRunProjectId(31L);
        report.setConclusion("PASS");
        report.setRiskLevel("LOW");
        report.setStatus(status);
        report.setTemplateId(7L);
        report.setTemplateName("标准版");
        report.setTemplateVersion("V1.1");
        report.setGeneratedName("系统生成");
        report.setGeneratedTime(LocalDateTime.of(2026, 11, 12, 17, 0));
        report.setCaseFlag(0);
        return report;
    }

    private BizTaskRunProject runningProject(String status) {
        BizTaskRunProject row = new BizTaskRunProject();
        row.setId(31L);
        row.setTaskId(5L);
        row.setRunId(3L);
        row.setProjectId(2L);
        row.setStatus(status);
        row.setReviewStatus(BizTaskRunProject.REVIEW_PENDING);
        row.setRiskLevel("LOW");
        row.setEndTime(LocalDateTime.of(2026, 11, 12, 16, 30));
        return row;
    }

    private BizProject project() {
        BizProject project = new BizProject();
        project.setId(2L);
        project.setProjectCode("CZB-2026-0301");
        project.setProjectName("城东产业园区基础设施建设项目");
        project.setUnit("城东开发区管委会");
        project.setBatch("2026 年第二批次");
        project.setApplyAmount(new java.math.BigDecimal("28500"));
        project.setMaterialCompleteness(100);
        project.setBondTerm("20 年");
        return project;
    }

    private BizTask task() {
        BizTask task = new BizTask();
        task.setId(5L);
        task.setName("第二批次智能审核任务");
        return task;
    }

    private BizReportTemplate template() {
        BizReportTemplate template = new BizReportTemplate();
        template.setId(7L);
        template.setName("标准版");
        template.setVersion("V1.1");
        template.setStatus(1);
        template.setContentHtml("<h2>一、项目基本情况</h2><span data-field=\"PROJECT_TABLE\"></span>"
                + "<h2>二、审核结论</h2><span data-field=\"CONCLUSION_BLOCK\"></span>"
                + "<h2>三、审核明细</h2><span data-field=\"ITEMS_TABLE\"></span>"
                + "<h2>四、处理建议</h2><span data-field=\"SUGGESTION_BLOCK\"></span>"
                + "<h2>五、追溯与留痕</h2><span data-field=\"TRACE_BLOCK\"></span>"
                + "<span data-field=\"SIGN_BLOCK\"></span>");
        return template;
    }

    private BizTaskRunProjectItem runItem() {
        BizTaskRunProjectItem item = new BizTaskRunProjectItem();
        item.setId(101L);
        item.setRunProjectId(31L);
        item.setSort(1);
        item.setDim("文本内一致性核验");
        item.setRuleCode("R-2026-062");
        item.setRuleDesc("一案两书关键要素同文一致性");
        item.setConclusion("PASS");
        item.setBasis("经比对，关键要素取值一致。");
        item.setConfirmResult("PASS");
        item.setConfirmOpinion("同意 AI 结论");
        item.setConfirmed(1);
        item.setRiskLevel("LOW");
        return item;
    }

    private BizAuditReportItem item() {
        BizAuditReportItem item = new BizAuditReportItem();
        item.setReportId(1L);
        item.setSort(1);
        item.setDim("文本内一致性核验");
        item.setAiConclusion("PASS");
        item.setAiBasis("经比对，关键要素取值一致。");
        item.setConfirmed(1);
        return item;
    }
}
