package cn.com.css.system.controller;

import cn.com.css.common.api.Result;
import cn.com.css.system.dto.AuditAnalysisVO;
import cn.com.css.system.dto.AuditAnomaliesVO;
import cn.com.css.system.dto.AuditAttentionVO;
import cn.com.css.system.dto.AuditCompareVO;
import cn.com.css.system.dto.AuditDisposalSaveRequest;
import cn.com.css.system.dto.AuditDisposalSlaVO;
import cn.com.css.system.dto.AuditDisposalVO;
import cn.com.css.system.dto.AuditExportFile;
import cn.com.css.system.dto.AuditExportVO;
import cn.com.css.system.dto.AuditIntegrityVO;
import cn.com.css.system.dto.AuditIntegritySnapshotVO;
import cn.com.css.system.dto.AuditIntegrityTrendVO;
import cn.com.css.system.dto.AuditLoginCheckVO;
import cn.com.css.system.dto.AuditLogDetailVO;
import cn.com.css.system.dto.AuditObjectDetailVO;
import cn.com.css.system.dto.AuditObjectListVO;
import cn.com.css.system.dto.AuditObjectRiskListVO;
import cn.com.css.system.dto.AuditOperatorBaselineListVO;
import cn.com.css.system.dto.AuditReportArchiveVO;
import cn.com.css.system.dto.AuditReportDetailVO;
import cn.com.css.system.dto.AuditReportVO;
import cn.com.css.system.dto.AuditReportCompareVO;
import cn.com.css.system.dto.AuditRuleEvalVO;
import cn.com.css.system.dto.AuditRuleSaveRequest;
import cn.com.css.system.dto.AuditRuleVO;
import cn.com.css.system.dto.AuditTimelineVO;
import cn.com.css.system.dto.AuditViewSaveRequest;
import cn.com.css.system.dto.AuditViewVO;
import cn.com.css.system.service.AuditInsightService;
import cn.com.css.system.service.AuditDisposalService;
import cn.com.css.system.service.AuditExportService;
import cn.com.css.system.service.AuditIntegritySnapshotService;
import cn.com.css.system.service.AuditRuleService;
import cn.com.css.system.service.AuditReportArchiveService;
import cn.com.css.system.service.AuditViewService;
import jakarta.validation.Valid;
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

/**
 * 审计工作台：日志检索统计、模块清单、哈希链校验、日志详情追溯、异常核查与 CSV 导出，仅审计管理员权限可访问。
 */
@RestController
@RequestMapping("/api/system/audit/workbench")
@RequiredArgsConstructor
public class AuditWorkbenchController {

    private final AuditInsightService auditInsightService;
    private final AuditViewService auditViewService;
    private final AuditExportService auditExportService;
    private final AuditDisposalService auditDisposalService;
    private final AuditIntegritySnapshotService auditIntegritySnapshotService;
    private final AuditRuleService auditRuleService;
    private final AuditReportArchiveService auditReportArchiveService;

    @GetMapping("/exports")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<List<AuditExportVO>> exports() {
        return Result.ok(auditExportService.recent());
    }

    @GetMapping("/views")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<List<AuditViewVO>> views() {
        return Result.ok(auditViewService.list());
    }

    @PostMapping("/views")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditViewVO> saveView(@Valid @RequestBody AuditViewSaveRequest request) {
        return Result.ok(auditViewService.create(request));
    }

    @DeleteMapping("/views/{id}")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<Void> deleteView(@PathVariable Long id) {
        auditViewService.remove(id);
        return Result.ok();
    }

    @PostMapping("/views/{id}/default")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditViewVO> defaultView(@PathVariable Long id) {
        return Result.ok(auditViewService.markDefault(id));
    }

    @GetMapping("/analysis")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditAnalysisVO> analysis(@RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String module,
                                            @RequestParam(required = false) String username,
                                            @RequestParam(required = false) String result,
                                            @RequestParam(required = false) String startDate,
                                            @RequestParam(required = false) String endDate) {
        return Result.ok(auditInsightService.analysis(keyword, module, username, result, startDate, endDate));
    }

    @GetMapping("/modules")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<List<String>> modules() {
        return Result.ok(auditInsightService.modules());
    }

    @GetMapping("/integrity")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditIntegrityVO> integrity() {
        return Result.ok(auditInsightService.integrity());
    }

    @GetMapping("/reports/compare")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditReportCompareVO> compareReports(@RequestParam Long leftId, @RequestParam Long rightId) {
        return Result.ok(auditInsightService.compareArchives(leftId, rightId));
    }

    @GetMapping("/rules")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<List<AuditRuleVO>> rules() {
        return Result.ok(auditRuleService.list());
    }

    @PostMapping("/rules")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditRuleVO> saveRule(@Valid @RequestBody AuditRuleSaveRequest request) {
        return Result.ok(auditRuleService.save(request));
    }

    @DeleteMapping("/rules/{id}")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<Void> deleteRule(@PathVariable Long id) {
        auditRuleService.remove(id);
        return Result.ok();
    }

    @PostMapping("/rules/{id}/follow-up")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditDisposalVO> followUpRule(@PathVariable Long id,
                                                @RequestParam(required = false) String startDate,
                                                @RequestParam(required = false) String endDate) {
        return Result.ok(auditRuleService.followUp(id, startDate, endDate));
    }

    @GetMapping("/rules/evaluate")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditRuleEvalVO> evaluateRules(@RequestParam(required = false) String startDate,
                                                 @RequestParam(required = false) String endDate) {
        return Result.ok(auditRuleService.evaluate(startDate, endDate));
    }

    @GetMapping("/integrity/snapshots")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditIntegrityTrendVO> integritySnapshots(@RequestParam(required = false) Integer limit) {
        return Result.ok(auditIntegritySnapshotService.trend(limit));
    }

    @PostMapping("/integrity/snapshots")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditIntegritySnapshotVO> saveIntegritySnapshot() {
        return Result.ok(auditIntegritySnapshotService.record(auditInsightService.integrity()));
    }

    @GetMapping("/integrity/export")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public ResponseEntity<byte[]> exportIntegrity() {
        AuditExportFile file = auditInsightService.exportIntegrityBreaks();
        String encoded = URLEncoder.encode(file.getFileName(), StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(file.getContent());
    }

    @GetMapping("/log/{id}")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditLogDetailVO> detail(@PathVariable Long id) {
        return Result.ok(auditInsightService.detail(id));
    }

    @GetMapping("/anomalies")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditAnomaliesVO> anomalies(@RequestParam(required = false) String startDate,
                                              @RequestParam(required = false) String endDate) {
        return Result.ok(auditInsightService.anomalies(startDate, endDate));
    }

    @GetMapping("/login-check")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditLoginCheckVO> loginCheck(@RequestParam String username,
                                                @RequestParam(required = false) String startDate,
                                                @RequestParam(required = false) String endDate) {
        return Result.ok(auditInsightService.loginCheck(username, startDate, endDate));
    }

    @GetMapping("/timeline")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditTimelineVO> timeline(@RequestParam String username,
                                            @RequestParam(required = false) String startDate,
                                            @RequestParam(required = false) String endDate) {
        return Result.ok(auditInsightService.timeline(username, startDate, endDate));
    }

    @GetMapping("/objects")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditObjectListVO> objects(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String startDate,
                                             @RequestParam(required = false) String endDate) {
        return Result.ok(auditInsightService.objects(keyword, startDate, endDate));
    }

    @GetMapping("/compare")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditCompareVO> compare(@RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String module,
                                          @RequestParam(required = false) String username,
                                          @RequestParam(required = false) String result,
                                          @RequestParam(required = false) String startDate,
                                          @RequestParam(required = false) String endDate) {
        return Result.ok(auditInsightService.compare(keyword, module, username, result, startDate, endDate));
    }

    @GetMapping("/operator-baseline")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditOperatorBaselineListVO> operatorBaseline(@RequestParam(required = false) String keyword,
                                                                @RequestParam(required = false) String module,
                                                                @RequestParam(required = false) String username,
                                                                @RequestParam(required = false) String result,
                                                                @RequestParam(required = false) String startDate,
                                                                @RequestParam(required = false) String endDate) {
        return Result.ok(auditInsightService.operatorBaseline(keyword, module, username, result,
                startDate, endDate));
    }

    @GetMapping("/disposals")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<List<AuditDisposalVO>> disposals(@RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String keyword) {
        return Result.ok(auditDisposalService.list(status, keyword));
    }

    @PostMapping("/disposals")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditDisposalVO> saveDisposal(@Valid @RequestBody AuditDisposalSaveRequest request) {
        return Result.ok(auditDisposalService.save(request));
    }

    @DeleteMapping("/disposals/{id}")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<Void> deleteDisposal(@PathVariable Long id) {
        auditDisposalService.remove(id);
        return Result.ok();
    }

    @GetMapping("/disposals/sla")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditDisposalSlaVO> disposalSla(@RequestParam(required = false) Integer slaHours) {
        return Result.ok(auditDisposalService.sla(slaHours));
    }

    @GetMapping("/object-risk")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditObjectRiskListVO> objectRisk(@RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) String startDate,
                                                    @RequestParam(required = false) String endDate,
                                                    @RequestParam(required = false) String disposal) {
        return Result.ok(auditInsightService.objectRisk(keyword, startDate, endDate, disposal));
    }

    @GetMapping("/attention")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditAttentionVO> attention(@RequestParam(required = false) String startDate,
                                              @RequestParam(required = false) String endDate) {
        return Result.ok(auditInsightService.attention(startDate, endDate));
    }

    @GetMapping("/object")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditObjectDetailVO> object(@RequestParam String module,
                                              @RequestParam String target,
                                              @RequestParam(required = false) String startDate,
                                              @RequestParam(required = false) String endDate) {
        return Result.ok(auditInsightService.objectDetail(module, target, startDate, endDate));
    }

    @GetMapping("/report")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditReportVO> report(@RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) String module,
                                        @RequestParam(required = false) String username,
                                        @RequestParam(required = false) String result,
                                        @RequestParam(required = false) String startDate,
                                        @RequestParam(required = false) String endDate) {
        return Result.ok(auditInsightService.report(keyword, module, username, result, startDate, endDate));
    }

    @GetMapping("/reports")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<List<AuditReportArchiveVO>> reports() {
        return Result.ok(auditReportArchiveService.recent());
    }

    @GetMapping("/reports/{id}")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public Result<AuditReportDetailVO> reportDetail(@PathVariable Long id) {
        return Result.ok(auditReportArchiveService.detail(id));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAuthority('system:audit:workbench')")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String module,
                                         @RequestParam(required = false) String username,
                                         @RequestParam(required = false) String result,
                                         @RequestParam(required = false) String startDate,
                                         @RequestParam(required = false) String endDate,
                                         @RequestParam(required = false) String scope,
                                         @RequestParam(required = false) Integer hour) {
        AuditExportFile file = auditInsightService.exportCsv(keyword, module, username, result,
                startDate, endDate, scope, hour);
        String encoded = URLEncoder.encode(file.getFileName(), StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(file.getContent());
    }
}
