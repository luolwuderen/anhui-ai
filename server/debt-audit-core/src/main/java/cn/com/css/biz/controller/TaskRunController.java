package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ExecRecordVO;
import cn.com.css.biz.dto.ExecTaskVO;
import cn.com.css.biz.dto.ExecWorkbenchVO;
import cn.com.css.biz.service.TaskRunService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/task-runs")
@RequiredArgsConstructor
public class TaskRunController {

    private final TaskRunService taskRunService;

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('exec:list')")
    public Result<PageResult<ExecTaskVO>> overview(PageQuery query,
                                                   @RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String publishStatus,
                                                   @RequestParam(required = false) String execStatus) {
        return Result.ok(taskRunService.page(query, keyword, publishStatus, execStatus));
    }

    @GetMapping("/tasks/{taskId}")
    @PreAuthorize("hasAuthority('exec:list')")
    public Result<ExecWorkbenchVO> workbench(@PathVariable Long taskId) {
        return Result.ok(taskRunService.workbench(taskId));
    }

    @GetMapping("/tasks/{taskId}/records")
    @PreAuthorize("hasAuthority('exec:list')")
    public Result<List<ExecRecordVO>> records(@PathVariable Long taskId) {
        return Result.ok(taskRunService.records(taskId));
    }

    @PostMapping("/tasks/{taskId}/execute")
    @AuditLog(module = "任务执行监控", action = "执行任务")
    @PreAuthorize("hasAuthority('exec:run')")
    public Result<Long> execute(@PathVariable Long taskId) {
        return Result.ok(taskRunService.execute(taskId));
    }

    @PostMapping("/{runId}/stop")
    @AuditLog(module = "任务执行监控", action = "终止执行")
    @PreAuthorize("hasAuthority('exec:stop')")
    public Result<Void> stop(@PathVariable Long runId) {
        taskRunService.stop(runId);
        return Result.ok();
    }
}
