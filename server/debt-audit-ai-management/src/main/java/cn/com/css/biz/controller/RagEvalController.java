package cn.com.css.biz.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.biz.dto.RagEvalBoardVO;
import cn.com.css.biz.dto.RagEvalCaseRequest;
import cn.com.css.biz.dto.RagEvalCaseVO;
import cn.com.css.biz.dto.RagEvalCompareVO;
import cn.com.css.biz.dto.RagEvalRunRequest;
import cn.com.css.biz.entity.BizRagEvalBatch;
import cn.com.css.biz.entity.BizRagEvalDetail;
import cn.com.css.biz.service.RagEvalService;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * RAG 评测（T11-01）：问题集维护、执行评测、批次与明细导出。
 */
@RestController
@RequestMapping("/api/ai/rag-eval")
@RequiredArgsConstructor
public class RagEvalController {

    private final RagEvalService ragEvalService;

    @GetMapping("/cases")
    @PreAuthorize("hasAuthority('ai:rag:view')")
    public Result<List<RagEvalCaseVO>> cases(@RequestParam(required = false) Long libId,
                                             @RequestParam(required = false) String status) {
        return Result.ok(ragEvalService.cases(libId, status));
    }

    @PostMapping("/cases")
    @AuditLog(module = "RAG 评测", action = "新增评测问题")
    @PreAuthorize("hasAuthority('ai:rag:manage')")
    public Result<RagEvalCaseVO> createCase(@Valid @RequestBody RagEvalCaseRequest request) {
        return Result.ok(ragEvalService.saveCase(null, request));
    }

    @PutMapping("/cases/{id}")
    @AuditLog(module = "RAG 评测", action = "修改评测问题")
    @PreAuthorize("hasAuthority('ai:rag:manage')")
    public Result<RagEvalCaseVO> updateCase(@PathVariable Long id,
                                            @Valid @RequestBody RagEvalCaseRequest request) {
        return Result.ok(ragEvalService.saveCase(id, request));
    }

    @DeleteMapping("/cases/{id}")
    @AuditLog(module = "RAG 评测", action = "删除评测问题")
    @PreAuthorize("hasAuthority('ai:rag:manage')")
    public Result<Void> deleteCase(@PathVariable Long id) {
        ragEvalService.deleteCase(id);
        return Result.ok();
    }

    @PostMapping("/run")
    @AuditLog(module = "RAG 评测", action = "执行评测")
    @PreAuthorize("hasAuthority('ai:rag:run')")
    public Result<BizRagEvalBatch> run(@RequestBody(required = false) RagEvalRunRequest request) {
        return Result.ok(ragEvalService.run(request,
                CurrentUserHolder.get() == null ? null : CurrentUserHolder.get().getRealName()));
    }

    @GetMapping("/batches")
    @PreAuthorize("hasAuthority('ai:rag:view')")
    public Result<List<BizRagEvalBatch>> batches() {
        return Result.ok(ragEvalService.batches());
    }

    /** 评测看板：批次趋势与维度聚合，只读不写审计 */
    @GetMapping("/board")
    @PreAuthorize("hasAuthority('ai:rag:view')")
    public Result<RagEvalBoardVO> board(@RequestParam(required = false) Integer limit,
                                        @RequestParam(required = false) Long libId) {
        return Result.ok(ragEvalService.board(limit, libId));
    }

    /** 批次对比：两次批次指标差与逐题变化，只读不写审计 */
    @GetMapping("/compare")
    @PreAuthorize("hasAuthority('ai:rag:view')")
    public Result<RagEvalCompareVO> compare(@RequestParam Long baseId, @RequestParam Long targetId) {
        return Result.ok(ragEvalService.compare(baseId, targetId));
    }

    @GetMapping("/batches/{id}/details")
    @PreAuthorize("hasAuthority('ai:rag:view')")
    public Result<List<BizRagEvalDetail>> details(@PathVariable Long id) {
        return Result.ok(ragEvalService.details(id));
    }

    @GetMapping("/batches/{id}/export")
    @AuditLog(module = "RAG 评测", action = "导出评测明细")
    @PreAuthorize("hasAuthority('ai:rag:export')")
    public ResponseEntity<byte[]> export(@PathVariable Long id) {
        BizRagEvalBatch batch = ragEvalService.batch(id);
        String fileName = "RAG评测明细-" + batch.getBatchNo() + ".csv";
        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(ragEvalService.exportCsv(id));
    }
}
