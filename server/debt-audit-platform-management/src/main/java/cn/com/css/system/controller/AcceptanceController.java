package cn.com.css.system.controller;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import cn.com.css.system.dto.AcceptanceStatsVO;
import cn.com.css.system.dto.UpdateAcceptanceRequest;
import cn.com.css.system.entity.SysAcceptanceCase;
import cn.com.css.system.service.AcceptanceService;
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
@RequestMapping("/api/acceptance/cases")
@RequiredArgsConstructor
public class AcceptanceController {

    private final AcceptanceService acceptanceService;

    @GetMapping
    @PreAuthorize("hasAuthority('acceptance:list')")
    public Result<PageResult<SysAcceptanceCase>> page(PageQuery query,
                                                      @RequestParam(required = false) String module,
                                                      @RequestParam(required = false) String result,
                                                      @RequestParam(required = false) String keyword) {
        return Result.ok(acceptanceService.page(query, module, result, keyword));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('acceptance:list')")
    public Result<AcceptanceStatsVO> stats() {
        return Result.ok(acceptanceService.stats());
    }

    @PutMapping("/{id}")
    @AuditLog(module = "验收管理", action = "执行验收用例")
    @PreAuthorize("hasAuthority('acceptance:execute')")
    public Result<Void> update(@PathVariable Long id, @RequestBody UpdateAcceptanceRequest request) {
        acceptanceService.update(id, request);
        return Result.ok();
    }

    @GetMapping("/export")
    @PreAuthorize("hasAuthority('acceptance:export')")
    public ResponseEntity<byte[]> export() {
        String fileName = URLEncoder.encode("验收报告.csv", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(acceptanceService.exportCsv());
    }
}
