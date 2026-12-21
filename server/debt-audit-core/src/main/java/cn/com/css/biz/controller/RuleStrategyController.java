package cn.com.css.biz.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.biz.dto.RuleExcludeRequest;
import cn.com.css.biz.dto.StrategyResolveVO;
import cn.com.css.biz.dto.StrategySaveRequest;
import cn.com.css.biz.dto.StrategyVO;
import cn.com.css.biz.entity.BizProjectRuleExclude;
import cn.com.css.biz.entity.BizRuleStrategy;
import cn.com.css.biz.service.StrategyService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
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
@RequestMapping("/api/rule/strategies")
@RequiredArgsConstructor
public class RuleStrategyController {

    private final StrategyService strategyService;

    @GetMapping("/page")
    @PreAuthorize("hasAuthority('rule:strategy')")
    public Result<PageResult<StrategyVO>> page(PageQuery query,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String analysisType,
                                               @RequestParam(required = false) String status) {
        return Result.ok(strategyService.page(query, keyword, analysisType, status));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('rule:strategy')")
    public Result<StrategyVO> detail(@PathVariable Long id) {
        return Result.ok(strategyService.detail(id));
    }

    @PostMapping
    @AuditLog(module = "规则库", action = "新增评审策略")
    @PreAuthorize("hasAuthority('rule:strategy:create')")
    public Result<BizRuleStrategy> create(@RequestBody StrategySaveRequest request) {
        return Result.ok(strategyService.create(request, CurrentUserHolder.get().getRealName()));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "规则库", action = "修改评审策略")
    @PreAuthorize("hasAuthority('rule:strategy:update')")
    public Result<BizRuleStrategy> update(@PathVariable Long id, @RequestBody StrategySaveRequest request) {
        return Result.ok(strategyService.update(id, request, CurrentUserHolder.get().getRealName()));
    }

    @PutMapping("/{id}/status")
    @AuditLog(module = "规则库", action = "启用停用评审策略")
    @PreAuthorize("hasAuthority('rule:strategy:status')")
    public Result<BizRuleStrategy> updateStatus(@PathVariable Long id, @RequestParam String status) {
        return Result.ok(strategyService.updateStatus(id, status, CurrentUserHolder.get().getRealName()));
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "规则库", action = "删除评审策略")
    @PreAuthorize("hasAuthority('rule:strategy:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        strategyService.delete(id);
        return Result.ok();
    }

    @GetMapping("/resolve")
    @PreAuthorize("hasAuthority('rule:strategy')")
    public Result<StrategyResolveVO> resolve(@RequestParam(required = false) String projectType,
                                             @RequestParam(required = false) String fundField,
                                             @RequestParam(required = false) Long projectId) {
        return Result.ok(strategyService.resolve(projectType, fundField, projectId));
    }

    @GetMapping("/exclusions")
    @PreAuthorize("hasAuthority('rule:strategy')")
    public Result<List<BizProjectRuleExclude>> exclusions(@RequestParam(required = false) Long projectId) {
        return Result.ok(strategyService.exclusions(projectId));
    }

    @PostMapping("/exclusions")
    @AuditLog(module = "规则库", action = "项目临时取消规则")
    @PreAuthorize("hasAuthority('rule:exclude')")
    public Result<BizProjectRuleExclude> exclude(@RequestBody RuleExcludeRequest request) {
        return Result.ok(strategyService.exclude(request, CurrentUserHolder.get().getRealName()));
    }

    @PostMapping("/exclusions/{id}/restore")
    @AuditLog(module = "规则库", action = "恢复项目规则")
    @PreAuthorize("hasAuthority('rule:exclude')")
    public Result<Void> restore(@PathVariable Long id) {
        strategyService.restore(id, CurrentUserHolder.get().getRealName());
        return Result.ok();
    }
}
