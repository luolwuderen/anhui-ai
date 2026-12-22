package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ReviewerRegionSaveRequest;
import cn.com.css.biz.dto.ReviewerRegionVO;
import cn.com.css.biz.service.ReviewerRegionService;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users/{userId}/review-regions")
@RequiredArgsConstructor
public class ReviewerRegionController {

    private final ReviewerRegionService reviewerRegionService;

    @GetMapping
    @PreAuthorize("hasAuthority('system:user:list') or hasAuthority('alloc:list')")
    public Result<List<ReviewerRegionVO>> list(@PathVariable Long userId) {
        return Result.ok(reviewerRegionService.listByUser(userId));
    }

    @PutMapping
    @PreAuthorize("hasAuthority('system:user:update')")
    @AuditLog(module = "用户管理", action = "保存审核区划")
    public Result<Void> save(@PathVariable Long userId,
                             @RequestBody ReviewerRegionSaveRequest request) {
        reviewerRegionService.save(userId, request);
        return Result.ok();
    }
}
