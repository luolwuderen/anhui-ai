package cn.com.css.system.controller;

import cn.com.css.common.api.Result;
import cn.com.css.system.dto.CreateParamRequest;
import cn.com.css.system.dto.UpdateParamRequest;
import cn.com.css.system.entity.SysAuditLog;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.service.ParamService;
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
 * 参数配置（T11-12）：参数按租户生效，未覆盖的参数回落默认租户出厂值。
 */
@RestController
@RequestMapping("/api/system/params")
@RequiredArgsConstructor
public class ParamController {

    private final ParamService paramService;

    @GetMapping
    @PreAuthorize("hasAuthority('system:param:list')")
    public Result<List<SysParam>> list() {
        return Result.ok(paramService.list());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('system:param:create')")
    public Result<SysParam> create(@RequestBody CreateParamRequest request) {
        return Result.ok(paramService.create(request));
    }

    @GetMapping("/changes")
    @PreAuthorize("hasAuthority('system:param:list')")
    public Result<List<SysAuditLog>> changes(@RequestParam(defaultValue = "50") int limit) {
        return Result.ok(paramService.changes(limit));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:param:update')")
    public Result<Void> update(@PathVariable Long id, @RequestBody UpdateParamRequest request) {
        paramService.update(id, request.getParamValue());
        return Result.ok();
    }

    @PutMapping("/{id}/reset")
    @PreAuthorize("hasAuthority('system:param:reset')")
    public Result<Void> reset(@PathVariable Long id) {
        paramService.reset(id);
        return Result.ok();
    }
}
