package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.ReportAnnotationRequest;
import cn.com.css.biz.dto.ReportAnnotationVO;
import cn.com.css.biz.dto.ReportDetailVO;
import cn.com.css.biz.dto.ReportItemVO;
import cn.com.css.biz.dto.ReportMarkCaseRequest;
import cn.com.css.biz.dto.ReportStatsVO;
import cn.com.css.biz.dto.ReportVO;
import cn.com.css.biz.entity.BizAuditReport;
import cn.com.css.biz.entity.BizAuditReportItem;
import cn.com.css.biz.entity.BizAuditReportPdf;
import cn.com.css.biz.entity.BizKbChunk;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizReportAnnotation;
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
import cn.com.css.biz.service.ReportHtmlRenderer;
import cn.com.css.biz.service.ReportPdfRenderer;
import cn.com.css.biz.service.ReportService;
import cn.com.css.biz.service.ReportSignService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.crypto.Sm3Util;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    private static final Set<String> MASK_CODES =
            Set.of("PROJ", "ORG", "AMT", "DOCNO", "DATE", "PERSON");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final BizAuditReportMapper reportMapper;
    private final BizAuditReportItemMapper reportItemMapper;
    private final BizAuditReportPdfMapper reportPdfMapper;
    private final BizReportAnnotationMapper annotationMapper;
    private final BizReportTemplateMapper templateMapper;
    private final BizTaskRunProjectMapper runProjectMapper;
    private final BizTaskRunProjectItemMapper runItemMapper;
    private final BizTaskMapper taskMapper;
    private final BizProjectMapper projectMapper;
    private final BizKbLibMapper kbLibMapper;
    private final BizKbDocMapper kbDocMapper;
    private final BizKbChunkMapper kbChunkMapper;
    private final ReportPdfRenderer pdfRenderer;
    private final ReportSignService signService;
    private final ObjectMapper objectMapper;

    @Override
    public ReportStatsVO stats() {
        ReportStatsVO stats = reportMapper.selectReportStats();
        if (stats == null) {
            stats = new ReportStatsVO();
        }
        return stats;
    }

    @Override
    public PageResult<ReportVO> page(PageQuery query, String keyword, String conclusion,
                                     String status, String caseFlag, String dateFrom, String dateTo) {
        Integer caseValue = null;
        if ("yes".equals(caseFlag)) {
            caseValue = 1;
        } else if ("no".equals(caseFlag)) {
            caseValue = 0;
        }
        Page<ReportVO> page = new Page<>(query.safePageNum(), query.safePageSize());
        IPage<ReportVO> rows = reportMapper.selectReportPage(page, keyword, conclusion, status,
                caseValue, dateFrom, dateTo);
        return PageResult.of(rows.getTotal(), rows.getRecords());
    }

    @Transactional
    @Override
    public ReportDetailVO detail(Long reportId) {
        BizAuditReport report = require(reportId);
        List<BizAuditReportItem> items = reportItemMapper.selectByReport(reportId);
        if (report.getContentHtml() == null || report.getContentHtml().isBlank()) {
            renderAndPersist(report, items);
        }
        ReportDetailVO detail = new ReportDetailVO();
        ReportVO vo = toVO(report);
        fillPdfMeta(vo, reportId);
        detail.setReport(vo);
        detail.setContentHtml(report.getContentHtml());        detail.setGeneratedTime(report.getGeneratedTime());
        detail.setItems(items.stream().map(this::toItemVO).toList());
        detail.setAnnotations(annotations(reportId));
        return detail;
    }

    @Transactional
    @Override
    public ReportDetailVO detailByRunProjectId(Long runProjectId) {
        if (runProjectId == null) {
            throw new BizException("复核项目参数不完整");
        }
        BizAuditReport report = reportMapper.selectOne(new LambdaQueryWrapper<BizAuditReport>()
                .eq(BizAuditReport::getRunProjectId, runProjectId)
                .orderByDesc(BizAuditReport::getId)
                .last("LIMIT 1"));
        if (report == null) {
            throw new BizException("该复核项目尚未生成审核报告");
        }
        return detail(report.getId());
    }

    @Override
    public String downloadFileName(Long reportId) {
        BizAuditReport report = require(reportId);
        return report.getReportNo() + "-" + safeName(report.getProjectName()) + "-项目审核报告.pdf";
    }

    @Transactional
    @Override
    public byte[] download(Long reportId) {
        BizAuditReport report = require(reportId);
        List<BizAuditReportItem> items = reportItemMapper.selectByReport(reportId);
        byte[] pdf = ensurePdf(report, items);
        reportPdfMapper.markExported(reportId);
        return pdf;
    }

    @Transactional
    @Override
    public ReportVO archive(Long reportId) {
        BizAuditReport report = require(reportId);
        if (!BizAuditReport.STATUS_FINAL.equals(report.getStatus())) {
            throw new BizException("仅终稿报告可归档；初稿请先完成人工复核确认");
        }
        // 归档即固化：确保终稿 PDF（含水印与签章留痕）已生成并落库
        ensurePdf(report, reportItemMapper.selectByReport(reportId));
        LoginUser user = CurrentUserHolder.get();
        report.setStatus(BizAuditReport.STATUS_ARCHIVED);
        report.setArchivedBy(user.getUserId());
        report.setArchivedName(displayName(user));
        report.setArchivedTime(LocalDateTime.now());
        report.setUpdateTime(LocalDateTime.now());
        reportMapper.updateById(report);
        return toVO(report);
    }

    @Transactional
    @Override
    public ReportVO markCase(Long reportId, ReportMarkCaseRequest request) {
        BizAuditReport report = require(reportId);
        ensureCaseMarkable(report);
        if (request == null || request.getCaseTitle() == null || request.getCaseTitle().isBlank()) {
            throw new BizException("请填写案例标题");
        }
        List<String> masks = request.getMaskCodes() == null ? List.of() : request.getMaskCodes().stream()
                .filter(MASK_CODES::contains).distinct().toList();
        if (masks.isEmpty()) {
            throw new BizException("请至少选择一项脱敏配置");
        }
        BizKbLib lib = resolveCaseLib(request.getKbId());
        LoginUser user = CurrentUserHolder.get();
        String title = request.getCaseTitle().trim();
        BizProject project = projectMapper.selectById(report.getProjectId());
        String content = desensitize(report, project, reportItemMapper.selectByReport(reportId), masks);

        BizKbDoc doc = new BizKbDoc();
        doc.setLibId(lib.getId());
        doc.setDocName(title);
        doc.setFileType("CASE");
        doc.setFileSize(content.length() + " 字");
        doc.setPageCount(1);
        doc.setChunkCount(1);
        doc.setStatus(BizKbDoc.STATUS_INDEXED);
        doc.setSourceType("REPORT_CASE");
        doc.setUploader(displayName(user));
        doc.setCreateTime(LocalDateTime.now());
        doc.setIndexTime(LocalDateTime.now());
        kbDocMapper.insert(doc);

        BizKbChunk chunk = new BizKbChunk();
        chunk.setDocId(doc.getId());
        chunk.setLibId(lib.getId());
        chunk.setChunkNo(1);
        chunk.setPageNo(1);
        chunk.setSection("典型案例");
        chunk.setContent(content);
        chunk.setCreateTime(LocalDateTime.now());
        kbChunkMapper.insert(chunk);

        lib.setFileCount((lib.getFileCount() == null ? 0 : lib.getFileCount()) + 1);
        lib.setChunkCount((lib.getChunkCount() == null ? 0 : lib.getChunkCount()) + 1);
        lib.setUpdateTime(LocalDateTime.now());
        kbLibMapper.updateById(lib);

        report.setCaseFlag(1);
        report.setCaseTitle(title);
        report.setCaseKbId(lib.getId());
        report.setCaseKbCode("KB-" + String.format("%04d", lib.getId()));
        report.setCaseKbName(lib.getName());
        report.setCaseMaskJson(toJson(masks));
        report.setCaseMarkedBy(displayName(user));
        report.setCaseMarkedAt(LocalDateTime.now());
        report.setUpdateTime(LocalDateTime.now());
        reportMapper.updateById(report);
        return toVO(report);
    }

    @Transactional
    @Override
    public ReportVO generateDraft(Long runProjectId) {
        BizTaskRunProject row = runProjectMapper.selectById(runProjectId);
        if (row == null) {
            throw new BizException("执行项目不存在");
        }
        BizAuditReport existing = findByRunProject(runProjectId);
        if (existing != null && !BizAuditReport.STATUS_DRAFT.equals(existing.getStatus())) {
            return toVO(existing);
        }
        BizAuditReport report = existing == null ? buildNew(row) : existing;
        report.setStatus(BizAuditReport.STATUS_DRAFT);
        report.setConclusion(resolveConclusion(row));
        report.setRiskLevel(row.getRiskLevel() == null ? "LOW" : row.getRiskLevel());
        report.setWatermark(BizAuditReport.WATERMARK_DRAFT);
        report.setRemark(row.getReviewOpinion());
        report.setGeneratedName(existing == null ? "系统生成" : existing.getGeneratedName());
        report.setGeneratedTime(existing == null ? LocalDateTime.now() : existing.getGeneratedTime());
        report.setUpdateTime(LocalDateTime.now());
        saveWithItems(report, row);
        return toVO(report);
    }

    @Transactional
    @Override
    public ReportVO generateFinal(Long runProjectId) {
        BizTaskRunProject row = runProjectMapper.selectById(runProjectId);
        if (row == null) {
            throw new BizException("执行项目不存在");
        }
        BizAuditReport report = findByRunProject(runProjectId);
        if (report == null) {
            report = buildNew(row);
        }
        if (BizAuditReport.STATUS_ARCHIVED.equals(report.getStatus())) {
            return toVO(report);
        }
        LoginUser user = CurrentUserHolder.get();
        LocalDateTime now = LocalDateTime.now();
        report.setStatus(BizAuditReport.STATUS_FINAL);
        report.setConclusion(resolveConclusion(row));
        report.setRiskLevel(row.getRiskLevel() == null ? "LOW" : row.getRiskLevel());
        report.setRemark(row.getReviewOpinion());
        report.setWatermark(BizAuditReport.WATERMARK_FINAL);
        if (report.getGeneratedTime() == null) {
            report.setGeneratedTime(now);
        }
        report.setFinalizedBy(user == null ? null : user.getUserId());
        report.setFinalizedName(displayName(user));
        report.setFinalizedTime(now);
        report.setUpdateTime(now);
        report.setVersionNo(report.getTemplateVersion());
        saveWithItems(report, row);
        signAndRender(report, reportItemMapper.selectByReport(report.getId()));
        return toVO(report);
    }

    @Override
    public List<ReportAnnotationVO> annotations(Long reportId) {
        LoginUser user = CurrentUserHolder.get();
        if (user == null) {
            return List.of();
        }
        return annotationMapper.selectMine(reportId, user.getUserId()).stream()
                .map(this::toAnnotationVO).toList();
    }

    @Transactional
    @Override
    public ReportAnnotationVO addAnnotation(Long reportId, ReportAnnotationRequest request) {
        require(reportId);
        if (request == null || request.getNote() == null || request.getNote().isBlank()) {
            throw new BizException("请填写批注内容");
        }
        LoginUser user = CurrentUserHolder.get();
        BizReportAnnotation annotation = new BizReportAnnotation();
        annotation.setReportId(reportId);
        annotation.setUserId(user.getUserId());
        annotation.setUserName(displayName(user));
        annotation.setQuote(trimToNull(request.getQuote()));
        annotation.setNote(request.getNote().trim());
        annotation.setType(trimToNull(request.getType()) == null ? "NOTE" : request.getType());
        annotation.setChapter(trimToNull(request.getChapter()));
        annotation.setCreateTime(LocalDateTime.now());
        annotationMapper.insert(annotation);
        return toAnnotationVO(annotation);
    }

    @Transactional
    @Override
    public void deleteAnnotation(Long reportId, Long annotationId) {
        BizReportAnnotation annotation = annotationMapper.selectById(annotationId);
        LoginUser user = CurrentUserHolder.get();
        if (annotation == null || !reportId.equals(annotation.getReportId())
                || user == null || !user.getUserId().equals(annotation.getUserId())) {
            throw new BizException("批注不存在或无权删除");
        }
        annotationMapper.deleteById(annotationId);
    }

    private void ensureCaseMarkable(BizAuditReport report) {
        if (!BizAuditReport.STATUS_ARCHIVED.equals(report.getStatus())) {
            throw new BizException(BizAuditReport.STATUS_DRAFT.equals(report.getStatus())
                    ? "初稿报告不可标记典型案例：需完成人工复核确认并生成终稿"
                    : "终稿报告需归档后才可标记典型案例");
        }
        if (Integer.valueOf(1).equals(report.getCaseFlag())) {
            throw new BizException("该报告已标记为典型案例");
        }
    }

    private BizKbLib resolveCaseLib(Long kbId) {
        BizKbLib lib = kbId == null ? null : kbLibMapper.selectById(kbId);
        if (lib == null) {
            List<BizKbLib> libs = kbLibMapper.selectList(new LambdaQueryWrapper<BizKbLib>()
                    .eq(BizKbLib::getType, "案例")
                    .orderByAsc(BizKbLib::getId)
                    .last("limit 1"));
            lib = libs.isEmpty() ? null : libs.get(0);
        }
        if (lib == null) {
            throw new BizException("未找到典型案例库，请先在知识库管理中创建案例库");
        }
        return lib;
    }

    private BizAuditReport buildNew(BizTaskRunProject row) {
        BizAuditReport report = new BizAuditReport();
        BizProject project = projectMapper.selectById(row.getProjectId());
        BizTask task = taskMapper.selectById(row.getTaskId());
        report.setProjectId(row.getProjectId());
        report.setProjectCode(project == null ? null : project.getProjectCode());
        report.setProjectName(project == null ? null : project.getProjectName());
        report.setBatchName(project != null && project.getBatch() != null ? project.getBatch()
                : (task == null ? null : task.getBatch()));
        report.setTaskId(row.getTaskId());
        report.setTaskName(task == null ? null : task.getName());
        report.setRunId(row.getRunId());
        report.setRunProjectId(row.getId());
        report.setReportNo(nextReportNo(report.getProjectCode(), row.getProjectId()));
        report.setCaseFlag(0);
        BizReportTemplate template = activeTemplate();
        if (template != null) {
            report.setTemplateId(template.getId());
            report.setTemplateName(template.getName());
            report.setTemplateVersion(template.getVersion());
            report.setVersionNo(template.getVersion());
        }
        report.setCreateTime(LocalDateTime.now());
        return report;
    }

    private void saveWithItems(BizAuditReport report, BizTaskRunProject row) {
        List<BizTaskRunProjectItem> items = runItemMapper.selectByRunProject(row.getId());
        if (report.getId() == null) {
            reportMapper.insert(report);
        } else {
            reportMapper.updateById(report);
        }
        reportItemMapper.delete(new LambdaQueryWrapper<BizAuditReportItem>()
                .eq(BizAuditReportItem::getReportId, report.getId()));
        int sort = 0;
        List<BizAuditReportItem> saved = new ArrayList<>();
        for (BizTaskRunProjectItem item : items) {
            BizAuditReportItem target = new BizAuditReportItem();
            target.setReportId(report.getId());
            target.setSort(++sort);
            target.setDim(item.getDim());
            target.setRuleCode(item.getRuleCode());
            target.setRuleDesc(item.getRuleDesc());
            target.setAiConclusion(item.getConclusion());
            target.setAiBasis(mergeBasis(item));
            target.setAiSummary(item.getSummary());
            target.setConfirmConclusion(item.getConfirmResult());
            target.setConfirmOpinion(item.getConfirmOpinion());
            target.setConfirmed(item.getConfirmed() == null ? 0 : item.getConfirmed());
            target.setRiskLevel(item.getRiskLevel() == null ? "LOW" : item.getRiskLevel());
            target.setLocationFile(item.getLocationFile());
            target.setLocationField(item.getLocationField());
            target.setTraceJson(toJson(Map.of(
                    "ruleCode", nullSafe(item.getRuleCode()),
                    "file", nullSafe(item.getLocationFile()),
                    "field", nullSafe(item.getLocationField()))));
            target.setCreateTime(LocalDateTime.now());
            reportItemMapper.insert(target);
            saved.add(target);
        }
        renderAndPersist(report, saved);
    }

    private void renderAndPersist(BizAuditReport report, List<BizAuditReportItem> items) {
        BizProject project = projectMapper.selectById(report.getProjectId());
        BizTask task = report.getTaskId() == null ? null : taskMapper.selectById(report.getTaskId());
        BizReportTemplate template = report.getTemplateId() == null
                ? activeTemplate() : templateMapper.selectById(report.getTemplateId());
        String html = ReportHtmlRenderer.render(report, project, task, items,
                template == null ? null : template.getContentHtml(), signInfo(report.getId()));
        report.setContentHtml(html);
        report.setContentJson(toJson(buildSnapshot(report, items)));
        if (report.getId() != null) {
            reportMapper.updateById(report);
        }
    }

    private void renderAndPersist(BizAuditReport report, List<BizAuditReportItem> items,
                                  ReportHtmlRenderer.SignInfo sign) {
        BizProject project = projectMapper.selectById(report.getProjectId());
        BizTask task = report.getTaskId() == null ? null : taskMapper.selectById(report.getTaskId());
        BizReportTemplate template = report.getTemplateId() == null
                ? activeTemplate() : templateMapper.selectById(report.getTemplateId());
        String html = ReportHtmlRenderer.render(report, project, task, items,
                template == null ? null : template.getContentHtml(), sign);
        report.setContentHtml(html);
        report.setContentJson(toJson(buildSnapshot(report, items)));
        if (report.getId() != null) {
            reportMapper.updateById(report);
        }
    }

    /**
     * 取得已固化 PDF：终稿校验 SM3 摘要，缺失时补生成；初稿按当前正文实时生成且不落库。
     */
    private byte[] ensurePdf(BizAuditReport report, List<BizAuditReportItem> items) {
        BizAuditReportPdf stored = findPdf(report.getId());
        if (stored != null && stored.getPdfContent() != null && stored.getPdfContent().length > 0) {
            String sm3 = Sm3Util.hex(stored.getPdfContent());
            if (stored.getPdfSm3() != null && !stored.getPdfSm3().isBlank() && !stored.getPdfSm3().equals(sm3)) {
                throw new BizException("报告文件摘要校验失败，文件可能被篡改，请联系系统管理员");
            }
            return stored.getPdfContent();
        }
        if (report.getContentHtml() == null || report.getContentHtml().isBlank()) {
            renderAndPersist(report, items);
        }
        if (BizAuditReport.STATUS_DRAFT.equals(report.getStatus())) {
            return pdfRenderer.render(report.getContentHtml(), watermarkLine(report));
        }
        return signAndRender(report, items).getPdfContent();
    }

    /**
     * 终稿签章与 PDF 固化：先以正文快照摘要调用签章服务，再回写签章信息并渲染 PDF。
     */
    private BizAuditReportPdf signAndRender(BizAuditReport report, List<BizAuditReportItem> items) {
        LocalDateTime signTime = report.getFinalizedTime() == null ? LocalDateTime.now() : report.getFinalizedTime();
        String contentSm3 = Sm3Util.hex(report.getReportNo() + "|" + report.getStatus() + "|"
                + nullSafe(report.getContentJson()) + "|" + DATE_TIME.format(signTime));
        ReportSignService.SignResult sign = signService.sign(report.getReportNo(), contentSm3,
                blankToDash(report.getFinalizedName()), signTime);
        ReportHtmlRenderer.SignInfo info = new ReportHtmlRenderer.SignInfo(sign.mode(), sign.signNo(),
                sign.signOrg(), sign.signTime() == null ? null : DATE_TIME.format(sign.signTime()),
                sign.contentSm3());
        renderAndPersist(report, items, info);
        byte[] pdf = pdfRenderer.render(report.getContentHtml(), watermarkLine(report));
        if (sign.sealImage() != null && sign.sealImage().length > 0) {
            pdf = pdfRenderer.stampSeal(pdf, sign.sealImage());
        }
        return savePdf(report.getId(), pdf, contentSm3, sign);
    }

    private BizAuditReportPdf savePdf(Long reportId, byte[] pdf, String contentSm3,
                                      ReportSignService.SignResult sign) {
        BizAuditReportPdf row = findPdf(reportId);
        boolean insert = row == null;
        if (row == null) {
            row = new BizAuditReportPdf();
            row.setReportId(reportId);
            row.setExportCount(0);
            row.setCreateTime(LocalDateTime.now());
        }
        row.setPdfContent(pdf);
        row.setPdfSm3(Sm3Util.hex(pdf));
        row.setPdfSize(pdf.length);
        row.setContentSm3(contentSm3);
        row.setSignMode(sign.mode());
        row.setSignNo(sign.signNo());
        row.setSignOrg(sign.signOrg());
        row.setSignTime(sign.signTime());
        row.setUpdateTime(LocalDateTime.now());
        if (insert) {
            reportPdfMapper.insert(row);
        } else {
            reportPdfMapper.updateById(row);
        }
        return row;
    }

    private BizAuditReportPdf findPdf(Long reportId) {
        if (reportId == null) {
            return null;
        }
        List<BizAuditReportPdf> rows = reportPdfMapper.selectList(new LambdaQueryWrapper<BizAuditReportPdf>()
                .eq(BizAuditReportPdf::getReportId, reportId));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private BizAuditReportPdf findPdfMeta(Long reportId) {
        return reportId == null ? null : reportPdfMapper.selectMeta(reportId);
    }

    private ReportHtmlRenderer.SignInfo signInfo(Long reportId) {
        BizAuditReportPdf meta = findPdfMeta(reportId);
        if (meta == null || meta.getSignMode() == null) {
            return null;
        }
        return new ReportHtmlRenderer.SignInfo(meta.getSignMode(), meta.getSignNo(), meta.getSignOrg(),
                meta.getSignTime() == null ? null : DATE_TIME.format(meta.getSignTime()), meta.getContentSm3());
    }

    private String watermarkLine(BizAuditReport report) {
        boolean draft = BizAuditReport.STATUS_DRAFT.equals(report.getStatus());
        LocalDateTime time = draft ? report.getGeneratedTime() : report.getFinalizedTime();
        return nullSafe(report.getReportNo()) + " · " + blankToDash(report.getWatermark()) + " · "
                + blankToDash(draft ? report.getGeneratedName() : report.getFinalizedName()) + " · "
                + DATE_TIME.format(time == null ? LocalDateTime.now() : time);
    }

    private String blankToDash(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }

    private Map<String, Object> buildSnapshot(BizAuditReport report, List<BizAuditReportItem> items) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("reportNo", report.getReportNo());
        snapshot.put("conclusion", report.getConclusion());
        snapshot.put("riskLevel", report.getRiskLevel());
        snapshot.put("status", report.getStatus());
        snapshot.put("items", items.stream().map(item -> Map.of(
                "sort", item.getSort() == null ? 0 : item.getSort(),
                "dim", nullSafe(item.getDim()),
                "ruleCode", nullSafe(item.getRuleCode()),
                "aiConclusion", nullSafe(item.getAiConclusion()),
                "confirmConclusion", nullSafe(item.getConfirmConclusion()))).toList());
        return snapshot;
    }

    private BizReportTemplate activeTemplate() {
        List<BizReportTemplate> list = templateMapper.selectList(new LambdaQueryWrapper<BizReportTemplate>()
                .eq(BizReportTemplate::getStatus, 1)
                .orderByAsc(BizReportTemplate::getId)
                .last("limit 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    private BizAuditReport findByRunProject(Long runProjectId) {
        List<BizAuditReport> rows = reportMapper.selectList(new LambdaQueryWrapper<BizAuditReport>()
                .eq(BizAuditReport::getRunProjectId, runProjectId)
                .last("limit 1"));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private BizAuditReport require(Long reportId) {
        BizAuditReport report = reportMapper.selectById(reportId);
        if (report == null) {
            throw new BizException("审核报告不存在");
        }
        return report;
    }

    private String resolveConclusion(BizTaskRunProject row) {
        if (row.getReviewResult() != null && !row.getReviewResult().isBlank()) {
            return row.getReviewResult();
        }
        if ("PASS".equals(row.getStatus())) {
            return "PASS";
        }
        if ("FAIL".equals(row.getStatus())) {
            return "FAIL";
        }
        return "INSUFFICIENT";
    }

    private String nextReportNo(String projectCode, Long projectId) {
        String base = "RPT-" + (projectCode == null || projectCode.isBlank()
                ? String.format("%04d", projectId)
                : projectCode.replaceFirst("^CZB-", ""));
        String candidate = base;
        int seq = 1;
        while (reportMapper.countByReportNo(candidate) > 0) {
            candidate = base + "-" + (++seq);
        }
        return candidate;
    }

    private String mergeBasis(BizTaskRunProjectItem item) {
        StringBuilder sb = new StringBuilder();
        if (item.getBasis() != null) {
            sb.append(item.getBasis());
        }
        if (item.getHint() != null && !item.getHint().isBlank()) {
            if (!sb.isEmpty()) {
                sb.append(" ");
            }
            sb.append("研判提示：").append(item.getHint());
        }
        return sb.toString();
    }

    private String desensitize(BizAuditReport report, BizProject project,
                               List<BizAuditReportItem> items, List<String> masks) {
        StringBuilder sb = new StringBuilder();
        sb.append("项目名称：").append(nullSafe(report.getProjectName())).append("。");
        if (project != null && project.getUnit() != null && !project.getUnit().isBlank()) {
            sb.append("申报单位：").append(project.getUnit()).append("。");
        }
        sb.append("案例来源：").append(report.getReportNo()).append("。项目结论：")
                .append(ReportHtmlRenderer.conclusionText(report.getConclusion())).append("。");
        if (report.getRemark() != null && !report.getRemark().isBlank()) {
            sb.append("复核意见：").append(report.getRemark()).append("。");
        }
        for (BizAuditReportItem item : items) {
            sb.append("审核项：").append(nullSafe(item.getDim())).append("；AI 结论：")
                    .append(ReportHtmlRenderer.conclusionText(item.getAiConclusion()))
                    .append("；依据：").append(nullSafe(item.getAiBasis()));
            if (item.getConfirmOpinion() != null && !item.getConfirmOpinion().isBlank()) {
                sb.append("；确认意见：").append(item.getConfirmOpinion());
            }
            sb.append("。");
        }
        String text = sb.toString();
        if (masks.contains("PROJ") && report.getProjectName() != null) {
            String type = project == null || project.getProjectType() == null
                    || project.getProjectType().isBlank() ? "基础设施" : project.getProjectType();
            text = text.replace(report.getProjectName(), "某市" + type + "项目");
        }
        if (masks.contains("ORG")) {
            text = text.replaceAll("[0-9A-HJ-NPQRTUWXY]{2}\\d{6}[0-9A-HJ-NPQRTUWXY]{10}", "〔统一社会信用代码已脱敏〕");
            text = text.replaceAll("(申报单位：|主管部门：)[^。；，]+", "$1某单位");
        }
        if (masks.contains("AMT")) {
            text = text.replaceAll("\\d[\\d,]*(?:\\.\\d+)?\\s*(?:万元|亿元|元)", "〔金额已脱敏〕");
        }
        if (masks.contains("DOCNO")) {
            text = text.replaceAll("[\\u4e00-\\u9fa5]{2,12}〔\\d{4}〕\\d+号", "〔文号已脱敏〕");
        }
        if (masks.contains("DATE")) {
            text = text.replaceAll("(\\d{4})\\s*[-年]\\s*(\\d{1,2})\\s*[-月]\\s*(\\d{1,2})\\s*日?",
                    "$1 年 $2 月");
        }
        if (masks.contains("PERSON")) {
            text = text.replaceAll("1[3-9]\\d{9}", "〔联系方式已脱敏〕");
            for (String name : List.of(nullSafe(report.getGeneratedName()),
                    nullSafe(report.getFinalizedName()), nullSafe(report.getCaseMarkedBy()))) {
                if (!name.isBlank() && !"—".equals(name)) {
                    text = text.replace(name, "〔人员已脱敏〕");
                }
            }
        }
        return text;
    }

    private ReportVO toVO(BizAuditReport report) {
        ReportVO vo = new ReportVO();
        BeanUtils.copyProperties(report, vo);
        return vo;
    }

    private void fillPdfMeta(ReportVO vo, Long reportId) {
        BizAuditReportPdf meta = findPdfMeta(reportId);
        if (meta == null) {
            return;
        }
        vo.setPdfSm3(meta.getPdfSm3());
        vo.setPdfSize(meta.getPdfSize());
        vo.setContentSm3(meta.getContentSm3());
        vo.setSignMode(meta.getSignMode());
        vo.setSignNo(meta.getSignNo());
        vo.setSignOrg(meta.getSignOrg());
        vo.setSignTime(meta.getSignTime());
        vo.setExportCount(meta.getExportCount());
        vo.setLastExportTime(meta.getLastExportTime());
    }

    private ReportItemVO toItemVO(BizAuditReportItem item) {
        ReportItemVO vo = new ReportItemVO();
        BeanUtils.copyProperties(item, vo);
        vo.setConfirmed(Integer.valueOf(1).equals(item.getConfirmed()));
        return vo;
    }

    private ReportAnnotationVO toAnnotationVO(BizReportAnnotation annotation) {
        ReportAnnotationVO vo = new ReportAnnotationVO();
        BeanUtils.copyProperties(annotation, vo);
        return vo;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return null;
        }
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String safeName(String value) {
        return value == null ? "项目" : value.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    private String displayName(LoginUser user) {
        if (user == null) {
            return "系统";
        }
        return user.getRealName() == null || user.getRealName().isBlank()
                ? user.getUsername() : user.getRealName();
    }
}
