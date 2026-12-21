package cn.com.css.system.controller;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import cn.com.css.system.dto.ReleaseOverviewVO;
import cn.com.css.system.dto.ReleasePublishRequest;
import cn.com.css.system.entity.SysBackupRecord;
import cn.com.css.system.entity.SysReleaseRecord;
import cn.com.css.system.service.ReleaseService;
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

/**
 * 版本发布与备份（系统管理）：发布与备份记录查询，发布/回滚/备份/恢复申请。
 */
@RestController
@RequestMapping("/api/system/releases")
@RequiredArgsConstructor
public class ReleaseController {

    private final ReleaseService releaseService;

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('system:release:list')")
    public Result<ReleaseOverviewVO> overview() {
        return Result.ok(releaseService.overview());
    }

    @GetMapping("/records")
    @PreAuthorize("hasAuthority('system:release:list')")
    public Result<PageResult<SysReleaseRecord>> records(PageQuery query,
                                                        @RequestParam(required = false) String keyword,
                                                        @RequestParam(required = false) String status) {
        return Result.ok(releaseService.pageReleases(query, keyword, status));
    }

    @GetMapping("/backups")
    @PreAuthorize("hasAuthority('system:release:list')")
    public Result<List<SysBackupRecord>> backups() {
        return Result.ok(releaseService.backups());
    }

    @PostMapping("/records")
    @AuditLog(module = "版本发布", action = "提交发布申请")
    @PreAuthorize("hasAuthority('system:release:publish')")
    public Result<Void> publish(@Valid @RequestBody ReleasePublishRequest request) {
        releaseService.publish(request);
        return Result.ok();
    }

    @PostMapping("/records/rollback")
    @AuditLog(module = "版本发布", action = "提交回滚申请")
    @PreAuthorize("hasAuthority('system:release:rollback')")
    public Result<Void> rollback(@RequestParam String version) {
        releaseService.rollback(version);
        return Result.ok();
    }

    @PostMapping("/backups")
    @AuditLog(module = "版本发布", action = "发起手动备份")
    @PreAuthorize("hasAuthority('system:release:backup')")
    public Result<Void> backupNow() {
        releaseService.backupNow();
        return Result.ok();
    }

    @PostMapping("/backups/{id}/restore")
    @AuditLog(module = "版本发布", action = "提交恢复申请")
    @PreAuthorize("hasAuthority('system:release:restore')")
    public Result<Void> restore(@PathVariable Long id) {
        releaseService.restore(id);
        return Result.ok();
    }
}
