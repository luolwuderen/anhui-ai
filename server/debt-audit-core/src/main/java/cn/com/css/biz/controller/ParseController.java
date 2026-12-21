package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ParseCreateRequest;
import cn.com.css.biz.dto.ParseStatsVO;
import cn.com.css.biz.entity.BizParseLog;
import cn.com.css.biz.entity.BizParseTask;
import cn.com.css.biz.service.ParseService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import jakarta.validation.Valid;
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
@RequestMapping("/api/parse")
@RequiredArgsConstructor
public class ParseController {

    private final ParseService parseService;

    @GetMapping("/tasks")
    @PreAuthorize("hasAuthority('parse:list')")
    public Result<PageResult<BizParseTask>> tasks(PageQuery query,
                                                  @RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) String status,
                                                  @RequestParam(required = false) String parseRoute) {
        return Result.ok(parseService.page(query, keyword, status, parseRoute));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('parse:list')")
    public Result<ParseStatsVO> stats() {
        return Result.ok(parseService.stats());
    }

    @GetMapping("/tasks/{id}/logs")
    @PreAuthorize("hasAuthority('parse:list')")
    public Result<List<BizParseLog>> logs(@PathVariable Long id) {
        return Result.ok(parseService.logs(id));
    }

    @PostMapping("/tasks")
    @AuditLog(module = "文档解析", action = "提交解析任务")
    @PreAuthorize("hasAuthority('parse:create')")
    public Result<BizParseTask> create(@Valid @RequestBody ParseCreateRequest request) {
        return Result.ok(parseService.create(request));
    }

    @PostMapping("/tasks/{id}/execute")
    @AuditLog(module = "文档解析", action = "执行解析")
    @PreAuthorize("hasAuthority('parse:execute')")
    public Result<BizParseTask> execute(@PathVariable Long id) {
        return Result.ok(parseService.execute(id));
    }
}
