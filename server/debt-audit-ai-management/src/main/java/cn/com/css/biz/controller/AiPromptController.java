package cn.com.css.biz.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.biz.dto.AiPromptAbRequest;
import cn.com.css.biz.dto.AiPromptAbVO;
import cn.com.css.biz.dto.AiPromptSaveRequest;
import cn.com.css.biz.dto.AiPromptVO;
import cn.com.css.biz.service.AiPromptAbService;
import cn.com.css.biz.service.AiPromptService;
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

/**
 * 提示词迭代（T11-03）：场景提示词版本管理与 A/B / 思考开关对比。
 */
@RestController
@RequestMapping("/api/ai/prompts")
@RequiredArgsConstructor
public class AiPromptController {

    private final AiPromptService promptService;
    private final AiPromptAbService abService;

    @GetMapping
    @PreAuthorize("hasAuthority('ai:prompt:view')")
    public Result<List<AiPromptVO>> prompts(@RequestParam(required = false) String scene) {
        return Result.ok(promptService.prompts(scene));
    }

    @GetMapping("/ab/history")
    @PreAuthorize("hasAuthority('ai:prompt:view')")
    public Result<List<AiPromptAbVO>> history(@RequestParam(required = false) String scene) {
        return Result.ok(abService.history(scene));
    }

    @GetMapping("/ab/{id}")
    @PreAuthorize("hasAuthority('ai:prompt:view')")
    public Result<AiPromptAbVO> abDetail(@PathVariable Long id) {
        return Result.ok(abService.detail(id));
    }

    @PostMapping("/ab/run")
    @AuditLog(module = "提示词迭代", action = "执行提示词对比")
    @PreAuthorize("hasAuthority('ai:prompt:run')")
    public Result<AiPromptAbVO> run(@Valid @RequestBody AiPromptAbRequest request) {
        return Result.ok(abService.run(request, operator()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('ai:prompt:view')")
    public Result<AiPromptVO> detail(@PathVariable Long id) {
        return Result.ok(promptService.detail(id));
    }

    @PostMapping
    @AuditLog(module = "提示词迭代", action = "新增提示词草稿")
    @PreAuthorize("hasAuthority('ai:prompt:manage')")
    public Result<AiPromptVO> create(@Valid @RequestBody AiPromptSaveRequest request) {
        return Result.ok(promptService.create(request, operator()));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "提示词迭代", action = "修改提示词草稿")
    @PreAuthorize("hasAuthority('ai:prompt:manage')")
    public Result<AiPromptVO> update(@PathVariable Long id,
                                     @Valid @RequestBody AiPromptSaveRequest request) {
        return Result.ok(promptService.update(id, request, operator()));
    }

    @PostMapping("/{id}/publish")
    @AuditLog(module = "提示词迭代", action = "发布提示词版本")
    @PreAuthorize("hasAuthority('ai:prompt:manage')")
    public Result<AiPromptVO> publish(@PathVariable Long id) {
        return Result.ok(promptService.publish(id, operator()));
    }

    @PostMapping("/{id}/copy")
    @AuditLog(module = "提示词迭代", action = "复制提示词版本")
    @PreAuthorize("hasAuthority('ai:prompt:manage')")
    public Result<AiPromptVO> copy(@PathVariable Long id) {
        return Result.ok(promptService.copy(id, operator()));
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "提示词迭代", action = "删除提示词草稿")
    @PreAuthorize("hasAuthority('ai:prompt:manage')")
    public Result<Void> delete(@PathVariable Long id) {
        promptService.deleteDraft(id);
        return Result.ok();
    }

    private String operator() {
        return CurrentUserHolder.get() == null ? null : CurrentUserHolder.get().getRealName();
    }
}
