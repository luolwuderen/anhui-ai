package cn.com.css.biz.controller;

import cn.com.css.biz.dto.AiUsageSummaryVO;
import cn.com.css.biz.dto.ResourceQueueVO;
import cn.com.css.biz.queue.ResourceQueueService;
import cn.com.css.biz.service.AiUsageService;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/ai/usage")
@RequiredArgsConstructor
public class AiUsageController {

    private final AiUsageService usageService;
    private final ResourceQueueService resourceQueueService;

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('ai:usage:view')")
    public Result<AiUsageSummaryVO> summary(@RequestParam(defaultValue = "14") int days) {
        return Result.ok(usageService.summary(days));
    }

    /** 解析 / 模型 / 规则三类资源队列的实时并发、排队与拒绝情况（只读）。 */
    @GetMapping("/queues")
    @PreAuthorize("hasAuthority('ai:usage:view')")
    public Result<List<ResourceQueueVO>> queues() {
        return Result.ok(resourceQueueService.stats());
    }

    @GetMapping("/export")
    @AuditLog(module = "AI 用量", action = "导出用量看板")
    @PreAuthorize("hasAuthority('ai:usage:export')")
    public ResponseEntity<byte[]> export(@RequestParam(defaultValue = "30") int days) {
        String fileName = "模型用量看板-" + LocalDate.now() + ".csv";
        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(usageService.exportCsv(days));
    }
}
