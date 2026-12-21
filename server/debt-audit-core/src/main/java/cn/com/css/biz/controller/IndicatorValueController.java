package cn.com.css.biz.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.biz.dto.IndicatorCorrectionRequest;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizIndicatorValueLog;
import cn.com.css.biz.service.IndicatorValueService;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/indicator/values")
@RequiredArgsConstructor
public class IndicatorValueController {

    private final IndicatorValueService valueService;

    @GetMapping
    @PreAuthorize("hasAuthority('indicator:list')")
    public Result<List<BizIndicatorValue>> list(@RequestParam(required = false) Long projectId,
                                                @RequestParam(required = false) Long indicatorId) {
        return Result.ok(valueService.list(projectId, indicatorId));
    }

    @GetMapping("/{id}/logs")
    @PreAuthorize("hasAuthority('indicator:list')")
    public Result<List<BizIndicatorValueLog>> logs(@PathVariable Long id) {
        return Result.ok(valueService.logs(id));
    }

    @PutMapping("/{id}/correct")
    @AuditLog(module = "指标值", action = "人工修正指标值")
    @PreAuthorize("hasAuthority('indicator:update')")
    public Result<BizIndicatorValue> correct(@PathVariable Long id,
                                             @Valid @RequestBody IndicatorCorrectionRequest request) {
        return Result.ok(valueService.correct(id, request, CurrentUserHolder.get().getRealName()));
    }
}
