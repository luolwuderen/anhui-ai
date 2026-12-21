package cn.com.css.open.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.common.api.Result;
import cn.com.css.open.dto.OpenAppRequest;
import cn.com.css.open.dto.OpenAppSecretVO;
import cn.com.css.open.dto.OpenAppVO;
import cn.com.css.open.service.OpenAppService;
import cn.com.css.system.audit.annotation.AuditLog;
import cn.com.css.system.entity.SysTenant;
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
 * 开放应用管理（T11-13）：创建、维护、启停与重置密钥。
 *
 * <p>密钥只在创建与重置时一次性返回明文，列表不含任何密钥信息；
 * 启停即时生效，停用后该应用已签发的令牌会因状态校验失败被拒绝。
 */
@RestController
@RequestMapping("/api/system/open-apps")
@RequiredArgsConstructor
public class OpenAppController {

    private final OpenAppService openAppService;

    @GetMapping
    @PreAuthorize("hasAuthority('system:openapp:list')")
    public Result<List<OpenAppVO>> list(@RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) Integer status) {
        return Result.ok(openAppService.list(keyword, status));
    }

    /** 可绑定租户：仅启用租户，供新建 / 编辑表单选择。 */
    @GetMapping("/tenants")
    @PreAuthorize("hasAuthority('system:openapp:list')")
    public Result<List<SysTenant>> tenants() {
        return Result.ok(openAppService.tenantOptions());
    }

    @PostMapping
    @AuditLog(module = "开放接口", action = "新建开放应用")
    @PreAuthorize("hasAuthority('system:openapp:create')")
    public Result<OpenAppSecretVO> create(@Valid @RequestBody OpenAppRequest request) {
        Long operatorId = CurrentUserHolder.get().getUserId();
        return Result.ok(openAppService.create(request, operatorId));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "开放接口", action = "修改开放应用")
    @PreAuthorize("hasAuthority('system:openapp:update')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody OpenAppRequest request) {
        openAppService.update(id, request);
        return Result.ok();
    }

    @PutMapping("/{id}/status")
    @AuditLog(module = "开放接口", action = "启停开放应用")
    @PreAuthorize("hasAuthority('system:openapp:update')")
    public Result<Void> changeStatus(@PathVariable Long id, @RequestParam Integer status) {
        openAppService.changeStatus(id, status);
        return Result.ok();
    }

    @PostMapping("/{id}/secret")
    @AuditLog(module = "开放接口", action = "重置应用密钥")
    @PreAuthorize("hasAuthority('system:openapp:secret')")
    public Result<OpenAppSecretVO> resetSecret(@PathVariable Long id) {
        return Result.ok(openAppService.resetSecret(id));
    }
}
