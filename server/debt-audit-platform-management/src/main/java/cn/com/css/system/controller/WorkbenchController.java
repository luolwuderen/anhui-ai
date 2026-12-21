package cn.com.css.system.controller;

import cn.com.css.common.api.Result;
import cn.com.css.system.dto.AuditWorkbenchVO;
import cn.com.css.system.dto.SecurityWorkbenchVO;
import cn.com.css.system.dto.SystemWorkbenchVO;
import cn.com.css.system.dto.WorkbenchReportVO;
import cn.com.css.system.service.WorkbenchService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 三员首页工作台：按角色隔离，系统管理员 / 安全管理员 / 审计管理员分别取各自口径。
 */
@RestController
@RequestMapping("/api/home/workbench")
@RequiredArgsConstructor
public class WorkbenchController {

    private final WorkbenchService workbenchService;

    @GetMapping("/system")
    @PreAuthorize("hasAuthority('system:user:list')")
    public Result<SystemWorkbenchVO> system() {
        return Result.ok(workbenchService.system());
    }

    @GetMapping("/security")
    @PreAuthorize("hasAnyAuthority('system:role:list', 'system:grant:list')")
    public Result<SecurityWorkbenchVO> security() {
        return Result.ok(workbenchService.security());
    }

    @GetMapping("/audit")
    @PreAuthorize("hasAuthority('system:audit:list')")
    public Result<AuditWorkbenchVO> audit() {
        return Result.ok(workbenchService.audit());
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyAuthority('system:user:list', 'system:role:list', 'system:grant:list', 'system:audit:list')")
    public Result<WorkbenchReportVO> summary(@RequestParam String type) {
        return Result.ok(workbenchService.report(type));
    }
}
