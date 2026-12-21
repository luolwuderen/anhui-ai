package cn.com.css.biz.controller;

import cn.com.css.biz.dto.SaveTaskRequest;
import cn.com.css.biz.dto.TaskDetailVO;
import cn.com.css.biz.dto.TaskVO;
import cn.com.css.biz.service.TaskService;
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

@RestController
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    @GetMapping
    @PreAuthorize("hasAuthority('task:list')")
    public Result<PageResult<TaskVO>> page(PageQuery query,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String publishStatus) {
        return Result.ok(taskService.page(query, keyword, publishStatus));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('task:list')")
    public Result<TaskDetailVO> detail(@PathVariable Long id) {
        return Result.ok(taskService.detail(id));
    }

    @PostMapping
    @AuditLog(module = "任务管理", action = "新建任务")
    @PreAuthorize("hasAuthority('task:create')")
    public Result<Long> create(@Valid @RequestBody SaveTaskRequest request) {
        return Result.ok(taskService.create(request));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "任务管理", action = "编辑任务")
    @PreAuthorize("hasAuthority('task:update')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody SaveTaskRequest request) {
        taskService.update(id, request);
        return Result.ok();
    }

    @PutMapping("/{id}/publish")
    @AuditLog(module = "任务管理", action = "发布任务")
    @PreAuthorize("hasAuthority('task:publish')")
    public Result<Void> publish(@PathVariable Long id) {
        taskService.publish(id);
        return Result.ok();
    }

    @PutMapping("/{id}/disable")
    @AuditLog(module = "任务管理", action = "停用任务")
    @PreAuthorize("hasAuthority('task:publish')")
    public Result<Void> disable(@PathVariable Long id) {
        taskService.disable(id);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "任务管理", action = "删除任务")
    @PreAuthorize("hasAuthority('task:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        taskService.delete(id);
        return Result.ok();
    }
}
