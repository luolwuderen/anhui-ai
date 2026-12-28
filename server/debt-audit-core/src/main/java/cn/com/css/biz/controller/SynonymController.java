package cn.com.css.biz.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.biz.dto.IndicatorOptionVO;
import cn.com.css.biz.dto.SynonymSaveRequest;
import cn.com.css.biz.dto.SynonymTrialRequest;
import cn.com.css.biz.dto.SynonymTrialVO;
import cn.com.css.biz.entity.BizIndicatorSynonym;
import cn.com.css.biz.service.SynonymService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

import java.util.List;

@RestController
@RequestMapping("/api/indicator/synonyms")
@RequiredArgsConstructor
public class SynonymController {

    private final SynonymService synonymService;

    @GetMapping("/page")
    @PreAuthorize("hasAuthority('indicator:syn')")
    public Result<PageResult<BizIndicatorSynonym>> page(PageQuery query,
                                                        @RequestParam(required = false) String keyword,
                                                        @RequestParam(required = false) String indicatorName,
                                                        @RequestParam(required = false) String indicatorCode,
                                                        @RequestParam(required = false) String word,
                                                        @RequestParam(required = false) String status) {
        return Result.ok(synonymService.page(query, keyword, indicatorName, indicatorCode, word, status));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('indicator:syn')")
    public Result<java.util.Map<String, Long>> stats() {
        return Result.ok(synonymService.stats());
    }

    @GetMapping("/indicator-options")
    @PreAuthorize("hasAuthority('indicator:syn')")
    public Result<List<IndicatorOptionVO>> indicatorOptions() {
        return Result.ok(synonymService.availableIndicators());
    }

    @PostMapping
    @AuditLog(module = "指标同义词库", action = "新增同义词组")
    @PreAuthorize("hasAuthority('indicator:syn:create')")
    public Result<BizIndicatorSynonym> create(@Valid @RequestBody SynonymSaveRequest request) {
        return Result.ok(synonymService.create(request, CurrentUserHolder.get().getRealName()));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "指标同义词库", action = "修改同义词组")
    @PreAuthorize("hasAuthority('indicator:syn:update')")
    public Result<BizIndicatorSynonym> update(@PathVariable Long id,
                                              @Valid @RequestBody SynonymSaveRequest request) {
        return Result.ok(synonymService.update(id, request, CurrentUserHolder.get().getRealName()));
    }

    @PutMapping("/{id}/status")
    @AuditLog(module = "指标同义词库", action = "启用停用同义词组")
    @PreAuthorize("hasAuthority('indicator:syn:status')")
    public Result<BizIndicatorSynonym> updateStatus(@PathVariable Long id, @RequestParam String status) {
        return Result.ok(synonymService.updateStatus(id, status, CurrentUserHolder.get().getRealName()));
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "指标同义词库", action = "删除同义词组")
    @PreAuthorize("hasAuthority('indicator:syn:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        synonymService.delete(id);
        return Result.ok();
    }

    @PostMapping("/trial")
    @PreAuthorize("hasAuthority('indicator:syn:test')")
    public Result<SynonymTrialVO> trial(@Valid @RequestBody SynonymTrialRequest request) {
        return Result.ok(synonymService.trial(request.getText()));
    }
}
