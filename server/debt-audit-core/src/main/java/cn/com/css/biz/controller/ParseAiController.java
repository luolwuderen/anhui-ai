package cn.com.css.biz.controller;

import cn.com.css.biz.dto.DocClassifyRequest;
import cn.com.css.biz.dto.DocClassifyVO;
import cn.com.css.biz.dto.MultimodalRequest;
import cn.com.css.biz.dto.MultimodalVO;
import cn.com.css.biz.dto.SensitiveScanRequest;
import cn.com.css.biz.dto.SensitiveScanVO;
import cn.com.css.biz.entity.BizParseTask;
import cn.com.css.biz.service.DocClassifyService;
import cn.com.css.biz.service.MultimodalParseService;
import cn.com.css.biz.service.ParseService;
import cn.com.css.biz.service.SensitiveWordScanService;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 解析小模型能力入口（T04-19/20/21）：分类、敏感词前置扫描、多模态图表页理解与人工纠正材料类型。
 */
@RestController
@RequestMapping("/api/parse/ai")
@RequiredArgsConstructor
public class ParseAiController {

    private final DocClassifyService classifyService;
    private final SensitiveWordScanService sensitiveService;
    private final MultimodalParseService multimodalService;
    private final ParseService parseService;

    @PostMapping("/classify")
    @PreAuthorize("hasAuthority('parse:classify')")
    public Result<DocClassifyVO> classify(@RequestBody DocClassifyRequest request) {
        return Result.ok(classifyService.classify(request));
    }

    @PostMapping("/sensitive/scan")
    @AuditLog(module = "文档解析", action = "敏感词前置扫描")
    @PreAuthorize("hasAuthority('parse:sensitive:scan')")
    public Result<SensitiveScanVO> scan(@RequestBody SensitiveScanRequest request) {
        return Result.ok(sensitiveService.scan(request));
    }

    @PostMapping("/multimodal")
    @PreAuthorize("hasAuthority('parse:multimodal')")
    public Result<MultimodalVO> multimodal(@RequestBody MultimodalRequest request) {
        return Result.ok(multimodalService.analyze(request));
    }

    @PutMapping("/tasks/{id}/doc-type")
    @AuditLog(module = "文档解析", action = "人工纠正材料类型")
    @PreAuthorize("hasAuthority('parse:classify')")
    public Result<BizParseTask> correctDocType(@PathVariable Long id, @RequestParam String docType) {
        return Result.ok(parseService.correctDocType(id, docType));
    }
}
