package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ProjectBudgetSaveRequest;
import cn.com.css.biz.dto.ProjectFinanceVO;
import cn.com.css.biz.dto.ProjectRevenueSaveRequest;
import cn.com.css.biz.entity.BizProjectBudget;
import cn.com.css.biz.entity.BizProjectRevenueDetail;
import cn.com.css.biz.service.ProjectFinanceService;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/projects/{projectId}/finance")
@RequiredArgsConstructor
public class ProjectFinanceController {

    private final ProjectFinanceService financeService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('task:list', 'task:create', 'task:update', 'exec:list', 'review:workbench')")
    public Result<ProjectFinanceVO> detail(@PathVariable Long projectId) {
        return Result.ok(financeService.detail(projectId));
    }

    @PostMapping("/budgets")
    @AuditLog(module = "项目财务明细", action = "保存预算明细")
    @PreAuthorize("hasAuthority('project:finance')")
    public Result<BizProjectBudget> saveBudget(@PathVariable Long projectId,
                                               @Valid @RequestBody ProjectBudgetSaveRequest request) {
        return Result.ok(financeService.saveBudget(projectId, request));
    }

    @DeleteMapping("/budgets/{rowId}")
    @AuditLog(module = "项目财务明细", action = "删除预算明细")
    @PreAuthorize("hasAuthority('project:finance')")
    public Result<Void> deleteBudget(@PathVariable Long projectId, @PathVariable Long rowId) {
        financeService.deleteBudget(projectId, rowId);
        return Result.ok();
    }

    @PostMapping("/revenues")
    @AuditLog(module = "项目财务明细", action = "保存收入明细")
    @PreAuthorize("hasAuthority('project:finance')")
    public Result<BizProjectRevenueDetail> saveRevenue(@PathVariable Long projectId,
                                                       @Valid @RequestBody ProjectRevenueSaveRequest request) {
        return Result.ok(financeService.saveRevenue(projectId, request));
    }

    @DeleteMapping("/revenues/{rowId}")
    @AuditLog(module = "项目财务明细", action = "删除收入明细")
    @PreAuthorize("hasAuthority('project:finance')")
    public Result<Void> deleteRevenue(@PathVariable Long projectId, @PathVariable Long rowId) {
        financeService.deleteRevenue(projectId, rowId);
        return Result.ok();
    }
}
