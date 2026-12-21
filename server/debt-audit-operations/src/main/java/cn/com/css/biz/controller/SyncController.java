package cn.com.css.biz.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.biz.dto.SyncLogItemVO;
import cn.com.css.biz.dto.SyncOverviewVO;
import cn.com.css.biz.entity.BizSyncLog;
import cn.com.css.biz.service.SyncService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/sync")
@RequiredArgsConstructor
public class SyncController {

    private final SyncService syncService;

    @GetMapping("/logs")
    @PreAuthorize("hasAuthority('sync:list')")
    public Result<PageResult<SyncLogItemVO>> logs(PageQuery query,
                                                  @RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) String batch,
                                                  @RequestParam(required = false) String direction,
                                                  @RequestParam(required = false) String status) {
        return Result.ok(syncService.page(query, keyword, batch, direction, status));
    }

    @GetMapping("/batches")
    @PreAuthorize("hasAuthority('sync:list')")
    public Result<List<String>> batches() {
        return Result.ok(syncService.batches());
    }

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('sync:list')")
    public Result<SyncOverviewVO> overview() {
        return Result.ok(syncService.overview());
    }

    @PostMapping("/pull")
    @AuditLog(module = "数据对接", action = "抽取待评审项目")
    @PreAuthorize("hasAuthority('sync:pull')")
    public Result<BizSyncLog> pull() {
        return Result.ok(syncService.pull(CurrentUserHolder.get().getUserId(), BizSyncLog.TRIGGER_MANUAL));
    }

    @PostMapping("/push")
    @AuditLog(module = "数据对接", action = "回传评审结果")
    @PreAuthorize("hasAuthority('sync:push')")
    public Result<BizSyncLog> push() {
        return Result.ok(syncService.push(CurrentUserHolder.get().getUserId(), BizSyncLog.TRIGGER_MANUAL));
    }

    @PostMapping("/push/retry")
    @AuditLog(module = "数据对接", action = "重推失败评审结果")
    @PreAuthorize("hasAuthority('sync:push')")
    public Result<BizSyncLog> retryPush() {
        return Result.ok(syncService.retryPush(CurrentUserHolder.get().getUserId()));
    }
}
