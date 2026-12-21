package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ReportAnnotationRequest;
import cn.com.css.biz.dto.ReportAnnotationVO;
import cn.com.css.biz.dto.ReportDetailVO;
import cn.com.css.biz.dto.ReportMarkCaseRequest;
import cn.com.css.biz.dto.ReportStatsVO;
import cn.com.css.biz.dto.ReportVO;
import cn.com.css.biz.service.ReportService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.common.crypto.Sm3Util;
import cn.com.css.system.audit.annotation.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('report:list')")
    public Result<ReportStatsVO> stats() {
        return Result.ok(reportService.stats());
    }

    @GetMapping
    @PreAuthorize("hasAuthority('report:list')")
    public Result<PageResult<ReportVO>> page(PageQuery query,
                                             @RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String conclusion,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) String caseFlag,
                                             @RequestParam(required = false) String dateFrom,
                                             @RequestParam(required = false) String dateTo) {
        return Result.ok(reportService.page(query, keyword, conclusion, status, caseFlag, dateFrom, dateTo));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('report:view')")
    public Result<ReportDetailVO> detail(@PathVariable Long id) {
        return Result.ok(reportService.detail(id));
    }

    @GetMapping("/{id}/download")
    @AuditLog(module = "审核报告", action = "下载报告")
    @PreAuthorize("hasAuthority('report:download')")
    public ResponseEntity<byte[]> download(@PathVariable Long id) {
        String fileName = reportService.downloadFileName(id);
        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        byte[] pdf = reportService.download(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .header("X-Report-Sm3", Sm3Util.hex(pdf))
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @PostMapping("/{id}/archive")
    @AuditLog(module = "审核报告", action = "归档报告")
    @PreAuthorize("hasAuthority('report:archive')")
    public Result<ReportVO> archive(@PathVariable Long id) {
        return Result.ok(reportService.archive(id));
    }

    @PostMapping("/{id}/case")
    @AuditLog(module = "审核报告", action = "标记典型案例")
    @PreAuthorize("hasAuthority('report:case')")
    public Result<ReportVO> markCase(@PathVariable Long id, @RequestBody ReportMarkCaseRequest request) {
        return Result.ok(reportService.markCase(id, request));
    }

    @GetMapping("/{id}/annotations")
    @PreAuthorize("hasAuthority('report:view')")
    public Result<List<ReportAnnotationVO>> annotations(@PathVariable Long id) {
        return Result.ok(reportService.annotations(id));
    }

    @PostMapping("/{id}/annotations")
    @AuditLog(module = "审核报告", action = "新增报告批注")
    @PreAuthorize("hasAuthority('report:view')")
    public Result<ReportAnnotationVO> addAnnotation(@PathVariable Long id,
                                                    @RequestBody ReportAnnotationRequest request) {
        return Result.ok(reportService.addAnnotation(id, request));
    }

    @DeleteMapping("/{id}/annotations/{annotationId}")
    @AuditLog(module = "审核报告", action = "删除报告批注")
    @PreAuthorize("hasAuthority('report:view')")
    public Result<Void> deleteAnnotation(@PathVariable Long id, @PathVariable Long annotationId) {
        reportService.deleteAnnotation(id, annotationId);
        return Result.ok();
    }

    @PostMapping("/generate")
    @AuditLog(module = "审核报告", action = "重新生成报告初稿")
    @PreAuthorize("hasAuthority('report:list')")
    public Result<ReportVO> generate(@RequestParam Long runProjectId) {
        return Result.ok(reportService.generateDraft(runProjectId));
    }
}
