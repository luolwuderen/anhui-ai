package cn.com.css.biz.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.biz.dto.AiTestRequest;
import cn.com.css.biz.dto.AiTestResultVO;
import cn.com.css.biz.dto.RuleBatchRequest;
import cn.com.css.biz.dto.RuleCaseRunVO;
import cn.com.css.biz.dto.RuleCategorySaveRequest;
import cn.com.css.biz.dto.RuleDetailVO;
import cn.com.css.biz.dto.RuleSaveRequest;
import cn.com.css.biz.dto.RuleTestRequest;
import cn.com.css.biz.dto.RuleTestResultVO;
import cn.com.css.biz.dto.RuleTreeVO;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.entity.BizRuleCategory;
import cn.com.css.biz.entity.BizRuleCase;
import cn.com.css.biz.entity.BizRuleVersion;
import cn.com.css.biz.service.RuleCaseService;
import cn.com.css.biz.service.RuleService;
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
import java.util.Map;

@RestController
@RequestMapping("/api/rule")
@RequiredArgsConstructor
public class RuleController {

    private final RuleService ruleService;
    private final RuleCaseService ruleCaseService;

    @GetMapping("/tree")
    @PreAuthorize("hasAuthority('rule:list')")
    public Result<RuleTreeVO> tree(@RequestParam(required = false) String keyword,
                                   @RequestParam(required = false) String status) {
        return Result.ok(ruleService.tree(keyword, status));
    }

    @GetMapping("/options")
    @PreAuthorize("hasAnyAuthority('rule:list','rule:strategy')")
    public Result<List<RuleTreeVO.RuleLiteVO>> options() {
        return Result.ok(ruleService.options());
    }

    @GetMapping("/categories")
    @PreAuthorize("hasAuthority('rule:list')")
    public Result<List<RuleTreeVO.CategoryVO>> categories() {
        return Result.ok(ruleService.categories());
    }

    @PostMapping("/categories")
    @AuditLog(module = "规则分类", action = "新增规则分类")
    @PreAuthorize("hasAuthority('rule:create')")
    public Result<BizRuleCategory> createCategory(@RequestBody RuleCategorySaveRequest request) {
        return Result.ok(ruleService.createCategory(request, CurrentUserHolder.get().getRealName()));
    }

    @PutMapping("/categories/{id}")
    @AuditLog(module = "规则分类", action = "修改规则分类")
    @PreAuthorize("hasAuthority('rule:update')")
    public Result<BizRuleCategory> updateCategory(@PathVariable Long id,
                                                  @RequestBody RuleCategorySaveRequest request) {
        return Result.ok(ruleService.updateCategory(id, request, CurrentUserHolder.get().getRealName()));
    }

    @DeleteMapping("/categories/{id}")
    @AuditLog(module = "规则分类", action = "删除规则分类")
    @PreAuthorize("hasAuthority('rule:delete')")
    public Result<Void> deleteCategory(@PathVariable Long id) {
        ruleService.deleteCategory(id, CurrentUserHolder.get().getRealName());
        return Result.ok();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('rule:list')")
    public Result<RuleDetailVO> detail(@PathVariable Long id) {
        return Result.ok(ruleService.detail(id));
    }

    @PostMapping
    @AuditLog(module = "规则库", action = "新增规则")
    @PreAuthorize("hasAuthority('rule:create')")
    public Result<BizRule> create(@RequestBody RuleSaveRequest request) {
        return Result.ok(ruleService.create(request, CurrentUserHolder.get().getRealName()));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "规则库", action = "修改规则配置")
    @PreAuthorize("hasAuthority('rule:update')")
    public Result<BizRule> update(@PathVariable Long id, @RequestBody RuleSaveRequest request) {
        return Result.ok(ruleService.update(id, request, CurrentUserHolder.get().getRealName()));
    }

    @PutMapping("/{id}/status")
    @AuditLog(module = "规则库", action = "启用停用规则")
    @PreAuthorize("hasAuthority('rule:status')")
    public Result<BizRule> updateStatus(@PathVariable Long id, @RequestParam String status) {
        return Result.ok(ruleService.updateStatus(id, status, CurrentUserHolder.get().getRealName()));
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "规则库", action = "删除规则")
    @PreAuthorize("hasAuthority('rule:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        ruleService.delete(id, CurrentUserHolder.get().getRealName());
        return Result.ok();
    }

    @PutMapping("/batch/status")
    @AuditLog(module = "规则库", action = "批量启用停用规则")
    @PreAuthorize("hasAuthority('rule:status')")
    public Result<Map<String, Object>> batchStatus(@RequestBody RuleBatchRequest request) {
        return Result.ok(ruleService.batchUpdateStatus(request.getIds(), request.getStatus(),
                CurrentUserHolder.get().getRealName()));
    }

    @PostMapping("/batch/delete")
    @AuditLog(module = "规则库", action = "批量删除规则")
    @PreAuthorize("hasAuthority('rule:delete')")
    public Result<Map<String, Object>> batchDelete(@RequestBody RuleBatchRequest request) {
        return Result.ok(ruleService.batchDelete(request.getIds(), CurrentUserHolder.get().getRealName()));
    }

    @PostMapping("/test")
    @PreAuthorize("hasAuthority('rule:test')")
    public Result<RuleTestResultVO> test(@RequestBody RuleTestRequest request) {
        return Result.ok(ruleService.test(request.getExpression(), request.getSampleData()));
    }

    @PostMapping("/{id}/test")
    @PreAuthorize("hasAuthority('rule:test')")
    public Result<RuleTestResultVO> testById(@PathVariable Long id,
                                             @RequestBody(required = false) RuleTestRequest request) {
        return Result.ok(ruleService.testById(id, request == null ? Map.of() : request.getSampleData()));
    }

    @PostMapping("/{id}/ai-test")
    @PreAuthorize("hasAuthority('rule:test')")
    public Result<AiTestResultVO> aiTest(@PathVariable Long id, @RequestBody AiTestRequest request) {
        return Result.ok(ruleService.aiTest(id, request == null ? null : request.getText()));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAuthority('rule:history')")
    public Result<List<BizRuleVersion>> history(@PathVariable Long id) {
        return Result.ok(ruleService.history(id));
    }

    @GetMapping("/{id}/cases")
    @PreAuthorize("hasAuthority('rule:case')")
    public Result<List<BizRuleCase>> cases(@PathVariable Long id) {
        return Result.ok(ruleCaseService.list(id));
    }

    @PostMapping("/{id}/cases")
    @AuditLog(module = "规则库", action = "新增规则用例")
    @PreAuthorize("hasAuthority('rule:case')")
    public Result<BizRuleCase> createCase(@PathVariable Long id, @RequestBody BizRuleCase request) {
        return Result.ok(ruleCaseService.create(id, request));
    }

    @PutMapping("/cases/{caseId}")
    @AuditLog(module = "规则库", action = "修改规则用例")
    @PreAuthorize("hasAuthority('rule:case')")
    public Result<BizRuleCase> updateCase(@PathVariable Long caseId, @RequestBody BizRuleCase request) {
        return Result.ok(ruleCaseService.update(caseId, request));
    }

    @DeleteMapping("/cases/{caseId}")
    @AuditLog(module = "规则库", action = "删除规则用例")
    @PreAuthorize("hasAuthority('rule:case')")
    public Result<Void> deleteCase(@PathVariable Long caseId) {
        ruleCaseService.delete(caseId);
        return Result.ok();
    }

    @PostMapping("/{id}/cases/run")
    @AuditLog(module = "规则库", action = "执行规则用例回归")
    @PreAuthorize("hasAuthority('rule:case')")
    public Result<RuleCaseRunVO.Summary> runCases(@PathVariable Long id) {
        return Result.ok(ruleCaseService.runRule(id));
    }

    @PostMapping("/cases/run-all")
    @AuditLog(module = "规则库", action = "执行全部规则用例回归")
    @PreAuthorize("hasAuthority('rule:case')")
    public Result<Map<String, Object>> runAllCases() {
        return Result.ok(ruleCaseService.runAll());
    }
}
