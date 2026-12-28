package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ReportDetailVO;
import cn.com.css.biz.dto.ReviewBatchRequest;
import cn.com.css.biz.dto.ReviewDetailVO;
import cn.com.css.biz.dto.ReviewFlowResultVO;
import cn.com.css.biz.dto.ReviewItemConfirmRequest;
import cn.com.css.biz.dto.ReviewProjectVO;
import cn.com.css.biz.dto.ReviewSubmitRequest;
import cn.com.css.biz.dto.ReviewTaskVO;
import cn.com.css.biz.service.ReviewService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    @GetMapping("/tasks")
    @PreAuthorize("hasAuthority('review:workbench')")
    public Result<List<ReviewTaskVO>> tasks() {
        return Result.ok(reviewService.tasks());
    }

    @GetMapping("/projects")
    @PreAuthorize("hasAuthority('review:workbench')")
    public Result<PageResult<ReviewProjectVO>> page(PageQuery query,
                                                    @RequestParam Long runId,
                                                    @RequestParam(required = false) String stage,
                                                    @RequestParam(required = false) String result,
                                                    @RequestParam(required = false) String keyword) {
        return Result.ok(reviewService.page(query, runId, stage, result, keyword));
    }

    @GetMapping("/projects/{runProjectId}")
    @PreAuthorize("hasAuthority('review:workbench')")
    public Result<ReviewDetailVO> detail(@PathVariable Long runProjectId) {
        return Result.ok(reviewService.detail(runProjectId));
    }

    @GetMapping("/projects/{runProjectId}/report")
    @PreAuthorize("hasAuthority('review:workbench')")
    public Result<ReportDetailVO> report(@PathVariable Long runProjectId) {
        return Result.ok(reviewService.reportDetail(runProjectId));
    }

    @PostMapping("/projects/{runProjectId}/items/{itemId}/confirm")
    @AuditLog(module = "人工复核", action = "确认审核项")
    @PreAuthorize("hasAuthority('review:handle')")
    public Result<ReviewDetailVO> confirmItem(@PathVariable Long runProjectId,
                                              @PathVariable Long itemId,
                                              @RequestBody ReviewItemConfirmRequest request) {
        return Result.ok(reviewService.confirmItem(runProjectId, itemId, request));
    }

    @PostMapping("/projects/{runProjectId}/submit")
    @AuditLog(module = "人工复核", action = "提交复核结论")
    @PreAuthorize("hasAuthority('review:handle')")
    public Result<ReviewFlowResultVO> submit(@PathVariable Long runProjectId,
                                             @RequestBody ReviewSubmitRequest request) {
        return Result.ok(reviewService.submit(runProjectId, request));
    }

    @PostMapping("/batch")
    @AuditLog(module = "人工复核", action = "一键复核")
    @PreAuthorize("hasAuthority('review:batch')")
    public Result<Integer> batch(@RequestBody ReviewBatchRequest request) {
        return Result.ok(reviewService.batch(request));
    }
}
