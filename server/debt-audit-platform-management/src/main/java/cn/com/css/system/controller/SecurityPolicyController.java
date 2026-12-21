package cn.com.css.system.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import cn.com.css.system.dto.SaveSecurityPolicyRequest;
import cn.com.css.system.entity.SysSecurityPolicy;
import cn.com.css.system.service.SecurityPolicyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/system/policy")
@RequiredArgsConstructor
public class SecurityPolicyController {

    private final SecurityPolicyService securityPolicyService;

    @GetMapping
    @PreAuthorize("hasAuthority('system:policy:list')")
    public Result<SysSecurityPolicy> current() {
        return Result.ok(securityPolicyService.current());
    }

    @GetMapping("/versions")
    @PreAuthorize("hasAuthority('system:policy:list')")
    public Result<List<SysSecurityPolicy>> versions() {
        return Result.ok(securityPolicyService.versions());
    }

    @PostMapping
    @AuditLog(module = "安全策略", action = "保存策略")
    @PreAuthorize("hasAuthority('system:policy:save')")
    public Result<SysSecurityPolicy> save(@Valid @RequestBody SaveSecurityPolicyRequest request) {
        return Result.ok(securityPolicyService.save(request, CurrentUserHolder.get().getUsername()));
    }

    @PostMapping("/restore/{version}")
    @AuditLog(module = "安全策略", action = "恢复历史版本")
    @PreAuthorize("hasAuthority('system:policy:restore')")
    public Result<SysSecurityPolicy> restore(@PathVariable Integer version) {
        return Result.ok(securityPolicyService.restore(version, CurrentUserHolder.get().getUsername()));
    }
}
