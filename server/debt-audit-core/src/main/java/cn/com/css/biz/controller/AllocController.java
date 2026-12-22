package cn.com.css.biz.controller;

import cn.com.css.biz.dto.AllocPageResult;
import cn.com.css.biz.dto.AssignRequest;
import cn.com.css.biz.dto.FlowActionRequest;
import cn.com.css.biz.dto.FlowLogVO;
import cn.com.css.biz.dto.ReviewFlowResultVO;
import cn.com.css.biz.dto.ReviewerCandidateVO;
import cn.com.css.biz.service.AllocFlowService;
import cn.com.css.biz.service.AllocService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/alloc")
@RequiredArgsConstructor
public class AllocController {

    private final AllocService allocService;
    private final AllocFlowService allocFlowService;

    @GetMapping("/page")
    @PreAuthorize("hasAuthority('alloc:list')")
    public Result<AllocPageResult> page(PageQuery query,
                                        @RequestParam(defaultValue = "pending") String tab,
                                        @RequestParam(required = false) String projectName,
                                        @RequestParam(required = false) String projectCode,
                                        @RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) String region,
                                        @RequestParam(required = false) String regionCode,
                                        @RequestParam(required = false) String status,
                                        @RequestParam(required = false) Long taskId,
                                        @RequestParam(required = false) String tier) {
        return Result.ok(allocService.page(query, tab, projectName, projectCode, keyword,
                region, regionCode, status, taskId, tier));
    }

    @GetMapping("/reviewers")
    @PreAuthorize("hasAuthority('alloc:list')")
    public Result<List<ReviewerCandidateVO>> reviewers(@RequestParam(required = false) Long taskId,
                                                        @RequestParam(required = false) Long projectId,
                                                        @RequestParam(required = false) String regionCode,
                                                        @RequestParam(required = false) String tier) {
        return Result.ok(allocService.reviewers(taskId, projectId, regionCode, tier));
    }

    @GetMapping("/flow-logs")
    @PreAuthorize("hasAuthority('alloc:list')")
    public Result<List<FlowLogVO>> flowLogs(@RequestParam Long taskId,
                                            @RequestParam Long projectId) {
        return Result.ok(allocService.flowLogs(taskId, projectId));
    }

    @PostMapping("/assign")
    @PreAuthorize("hasAuthority('alloc:assign')")
    @AuditLog(module = "项目分配", action = "分配项目")
    public Result<Integer> assign(@Valid @RequestBody AssignRequest request) {
        return Result.ok(allocService.assign(request, false, request.getAssignType()));
    }

    @PostMapping("/reassign")
    @PreAuthorize("hasAuthority('alloc:reassign')")
    @AuditLog(module = "项目分配", action = "改派项目")
    public Result<Integer> reassign(@Valid @RequestBody AssignRequest request) {
        return Result.ok(allocService.assign(request, true, request.getAssignType()));
    }

    @PostMapping("/flow/report-province")
    @PreAuthorize("hasAuthority('review:handle')")
    @AuditLog(module = "流转管理", action = "上报省厅")
    public Result<ReviewFlowResultVO> reportProvince(@Valid @RequestBody FlowActionRequest request) {
        return Result.ok(allocFlowService.reportToProvince(request));
    }

    @PostMapping("/flow/complete-province")
    @PreAuthorize("hasAuthority('review:handle')")
    @AuditLog(module = "流转管理", action = "省厅审核完成")
    public Result<ReviewFlowResultVO> completeProvince(@Valid @RequestBody FlowActionRequest request) {
        return Result.ok(allocFlowService.completeProvinceReview(request));
    }

    @PostMapping("/flow/return")
    @PreAuthorize("hasAuthority('review:handle')")
    @AuditLog(module = "流转管理", action = "退回补正")
    public Result<ReviewFlowResultVO> returnProject(@Valid @RequestBody FlowActionRequest request) {
        return Result.ok(allocFlowService.returnProject(request));
    }
}
