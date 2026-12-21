package cn.com.css.system.controller;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import cn.com.css.system.dto.ComplianceStatsVO;
import cn.com.css.system.dto.UpdateComplianceRequest;
import cn.com.css.system.entity.SysComplianceItem;
import cn.com.css.system.service.ComplianceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/acceptance/compliance")
@RequiredArgsConstructor
public class ComplianceController {

    private final ComplianceService complianceService;

    @GetMapping
    @PreAuthorize("hasAuthority('compliance:list')")
    public Result<PageResult<SysComplianceItem>> page(PageQuery query,
                                                      @RequestParam(required = false) String category,
                                                      @RequestParam(required = false) String result,
                                                      @RequestParam(required = false) String keyword) {
        return Result.ok(complianceService.page(query, category, result, keyword));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('compliance:list')")
    public Result<ComplianceStatsVO> stats() {
        return Result.ok(complianceService.stats());
    }

    @PutMapping("/{id}")
    @AuditLog(module = "等保自查", action = "更新自查结论")
    @PreAuthorize("hasAuthority('compliance:update')")
    public Result<Void> update(@PathVariable Long id, @RequestBody UpdateComplianceRequest request) {
        complianceService.update(id, request);
        return Result.ok();
    }

    @GetMapping("/export")
    @PreAuthorize("hasAuthority('compliance:export')")
    public ResponseEntity<byte[]> export() {
        String fileName = URLEncoder.encode("等保自查表.csv", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(complianceService.exportCsv());
    }
}
