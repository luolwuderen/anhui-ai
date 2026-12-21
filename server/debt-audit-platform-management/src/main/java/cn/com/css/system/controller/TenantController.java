package cn.com.css.system.controller;

import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import cn.com.css.system.dto.TenantRequest;
import cn.com.css.system.entity.SysTenant;
import cn.com.css.system.service.TenantService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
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
 * 租户管理（T11-12）：租户维护与当前租户切换。
 * 切换通过请求头 X-Tenant-Id 生效，由租户过滤器校验权限与租户状态。
 */
@RestController
@RequestMapping("/api/system/tenants")
@RequiredArgsConstructor
public class TenantController {

    private final TenantService tenantService;

    @GetMapping
    @PreAuthorize("hasAuthority('system:tenant:list')")
    public Result<List<SysTenant>> list(@RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) Integer status) {
        return Result.ok(tenantService.list(keyword, status));
    }

    /** 顶栏切换租户用：仅返回启用租户。 */
    @GetMapping("/options")
    @PreAuthorize("hasAuthority('system:tenant:switch')")
    public Result<List<SysTenant>> options() {
        return Result.ok(tenantService.options());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('system:tenant:list')")
    public Result<SysTenant> detail(@PathVariable Long id) {
        return Result.ok(tenantService.get(id));
    }

    @PostMapping
    @AuditLog(module = "租户管理", action = "新建租户")
    @PreAuthorize("hasAuthority('system:tenant:create')")
    public Result<Long> create(@Valid @RequestBody TenantRequest request) {
        return Result.ok(tenantService.create(request));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "租户管理", action = "修改租户")
    @PreAuthorize("hasAuthority('system:tenant:update')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody TenantRequest request) {
        tenantService.update(id, request);
        return Result.ok();
    }

    @PutMapping("/{id}/status")
    @AuditLog(module = "租户管理", action = "启停租户")
    @PreAuthorize("hasAuthority('system:tenant:update')")
    public Result<Void> changeStatus(@PathVariable Long id, @RequestParam Integer status) {
        tenantService.changeStatus(id, status);
        return Result.ok();
    }
}
