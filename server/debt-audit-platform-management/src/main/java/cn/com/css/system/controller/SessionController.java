package cn.com.css.system.controller;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import cn.com.css.system.dto.UserSessionVO;
import cn.com.css.system.service.SessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 在线会话管理：查看登录终端并支持强制下线。
 */
@RestController
@RequestMapping("/api/system/sessions")
@RequiredArgsConstructor
public class SessionController {

    private final SessionService sessionService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('system:session:list', 'system:user:list')")
    public Result<PageResult<UserSessionVO>> page(PageQuery query,
                                                  @RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) Long userId,
                                                  @RequestParam(required = false) String ip,
                                                  @RequestParam(required = false) Integer status) {
        return Result.ok(sessionService.page(query, keyword, userId, ip, status));
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "用户管理", action = "强制下线会话")
    @PreAuthorize("hasAuthority('system:session:kick')")
    public Result<Void> kick(@PathVariable Long id) {
        sessionService.revokeById(id);
        return Result.ok();
    }
}
