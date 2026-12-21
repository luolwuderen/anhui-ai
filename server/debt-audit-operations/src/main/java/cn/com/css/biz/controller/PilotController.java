package cn.com.css.biz.controller;

import cn.com.css.biz.dto.PilotBatchVO;
import cn.com.css.biz.dto.PilotDetailVO;
import cn.com.css.biz.dto.PilotStatsVO;
import cn.com.css.biz.dto.PilotTaskOptionVO;
import cn.com.css.biz.dto.SavePilotBatchRequest;
import cn.com.css.biz.service.PilotService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping("/api/pilot")
@RequiredArgsConstructor
public class PilotController {

    private final PilotService pilotService;

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('pilot:list')")
    public Result<PilotStatsVO> stats() {
        return Result.ok(pilotService.stats());
    }

    @GetMapping("/batches")
    @PreAuthorize("hasAuthority('pilot:list')")
    public Result<PageResult<PilotBatchVO>> page(PageQuery query,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String status) {
        return Result.ok(pilotService.page(query, keyword, status));
    }

    @GetMapping("/tasks/options")
    @PreAuthorize("hasAuthority('pilot:create')")
    public Result<List<PilotTaskOptionVO>> taskOptions() {
        return Result.ok(pilotService.taskOptions());
    }

    @PostMapping("/batches")
    @AuditLog(module = "试点运行", action = "新建试点批次")
    @PreAuthorize("hasAuthority('pilot:create')")
    public Result<Long> create(@Valid @RequestBody SavePilotBatchRequest request) {
        return Result.ok(pilotService.create(request));
    }

    @GetMapping("/batches/{id}")
    @PreAuthorize("hasAuthority('pilot:list')")
    public Result<PilotDetailVO> detail(@PathVariable Long id) {
        return Result.ok(pilotService.detail(id));
    }

    @PostMapping("/batches/{id}/start")
    @AuditLog(module = "试点运行", action = "启动试点批次")
    @PreAuthorize("hasAuthority('pilot:start')")
    public Result<PilotBatchVO> start(@PathVariable Long id) {
        return Result.ok(pilotService.start(id));
    }

    @GetMapping("/batches/{id}/report")
    @AuditLog(module = "试点运行", action = "导出试点运行报告")
    @PreAuthorize("hasAuthority('pilot:report')")
    public ResponseEntity<byte[]> report(@PathVariable Long id) {
        String fileName = pilotService.reportFileName(id);
        return download(fileName, "application/msword", pilotService.report(id));
    }

    @GetMapping("/batches/{id}/config-assets")
    @AuditLog(module = "试点运行", action = "导出配置资产")
    @PreAuthorize("hasAuthority('pilot:config')")
    public ResponseEntity<byte[]> configAssets(@PathVariable Long id) {
        String fileName = pilotService.configFileName(id);
        return download(fileName, "application/json", pilotService.configAssets(id));
    }

    private ResponseEntity<byte[]> download(String fileName, String mediaType, byte[] body) {
        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType(mediaType))
                .body(body);
    }
}
