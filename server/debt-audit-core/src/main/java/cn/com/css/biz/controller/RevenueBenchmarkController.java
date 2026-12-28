package cn.com.css.biz.controller;

import cn.com.css.biz.dto.RevenueBenchmarkSaveRequest;
import cn.com.css.biz.entity.BizRevenueBenchmark;
import cn.com.css.biz.service.RevenueBenchmarkService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/revenue-benchmarks")
@RequiredArgsConstructor
public class RevenueBenchmarkController {

    private final RevenueBenchmarkService benchmarkService;

    @GetMapping
    @PreAuthorize("hasAuthority('benchmark:list')")
    public Result<PageResult<BizRevenueBenchmark>> page(PageQuery query,
                                                        @RequestParam(required = false) String incomeType,
                                                        @RequestParam(required = false) String status,
                                                        @RequestParam(required = false) String keyword) {
        return Result.ok(benchmarkService.page(query, incomeType, status, keyword));
    }

    @PostMapping
    @AuditLog(module = "收入基准", action = "保存收入基准")
    @PreAuthorize("hasAuthority('benchmark:edit')")
    public Result<BizRevenueBenchmark> save(@Valid @RequestBody RevenueBenchmarkSaveRequest request) {
        return Result.ok(benchmarkService.save(request));
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "收入基准", action = "删除收入基准")
    @PreAuthorize("hasAuthority('benchmark:edit')")
    public Result<Void> delete(@PathVariable Long id) {
        benchmarkService.delete(id);
        return Result.ok();
    }
}
