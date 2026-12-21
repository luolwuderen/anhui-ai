package cn.com.css.system.controller;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import cn.com.css.system.dto.RoleBatchRequest;
import cn.com.css.system.dto.RoleDetailVO;
import cn.com.css.system.dto.RoleImportResultVO;
import cn.com.css.system.dto.RoleRequest;
import cn.com.css.system.dto.UserVO;
import cn.com.css.system.entity.SysRole;
import cn.com.css.system.service.RoleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/system/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('system:role:list', 'system:user:grant')")
    public Result<List<SysRole>> list(@RequestParam(required = false, defaultValue = "false") boolean all) {
        return Result.ok(roleService.list(all));
    }

    @GetMapping("/page")
    @PreAuthorize("hasAuthority('system:role:list')")
    public Result<PageResult<SysRole>> page(PageQuery query,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) Integer status) {
        return Result.ok(roleService.page(query, keyword, status));
    }

    @GetMapping("/{id}/users")
    @PreAuthorize("hasAuthority('system:role:list')")
    public Result<PageResult<UserVO>> members(@PathVariable Long id,
                                              PageQuery query,
                                              @RequestParam(required = false) String keyword) {
        return Result.ok(roleService.pageMembers(id, query, keyword));
    }

    @DeleteMapping("/{id}/users/{userId}")
    @AuditLog(module = "角色管理", action = "移除角色成员")
    @PreAuthorize("hasAuthority('system:role:user:remove')")
    public Result<Void> removeMember(@PathVariable Long id, @PathVariable Long userId) {
        roleService.removeMember(id, userId);
        return Result.ok();
    }

    @GetMapping("/{id}/candidates")
    @PreAuthorize("hasAuthority('system:role:list')")
    public Result<PageResult<UserVO>> candidates(@PathVariable Long id,
                                                 PageQuery query,
                                                 @RequestParam(required = false) String keyword) {
        return Result.ok(roleService.pageCandidates(id, query, keyword));
    }

    @PostMapping("/{id}/users/{userId}")
    @AuditLog(module = "角色管理", action = "添加角色成员")
    @PreAuthorize("hasAuthority('system:role:user:add')")
    public Result<Void> addMember(@PathVariable Long id, @PathVariable Long userId) {
        roleService.addMember(id, userId);
        return Result.ok();
    }

    @PutMapping("/batch/status")
    @AuditLog(module = "角色管理", action = "批量变更角色状态")
    @PreAuthorize("hasAuthority('system:role:batch')")
    public Result<Void> batchStatus(@RequestBody RoleBatchRequest request) {
        roleService.batchStatus(request.getIds(), request.getStatus());
        return Result.ok();
    }

    @GetMapping("/{id}/detail")
    @PreAuthorize("hasAuthority('system:role:list')")
    public Result<RoleDetailVO> detail(@PathVariable Long id) {
        return Result.ok(roleService.detail(id));
    }

    @GetMapping("/export")
    @AuditLog(module = "角色管理", action = "导出角色配置")
    @PreAuthorize("hasAuthority('system:role:export')")
    public ResponseEntity<byte[]> export() {
        String fileName = URLEncoder.encode("角色配置.json", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.APPLICATION_JSON)
                .body(roleService.exportJson().getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/import")
    @AuditLog(module = "角色管理", action = "导入角色配置")
    @PreAuthorize("hasAuthority('system:role:import')")
    public Result<RoleImportResultVO> importRoles(@RequestParam("file") MultipartFile file) {
        return Result.ok(roleService.importJson(file));
    }

    @PostMapping
    @AuditLog(module = "角色管理", action = "新建角色")
    @PreAuthorize("hasAuthority('system:role:create')")
    public Result<Long> create(@Valid @RequestBody RoleRequest request) {
        return Result.ok(roleService.create(request));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "角色管理", action = "修改角色")
    @PreAuthorize("hasAuthority('system:role:update')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody RoleRequest request) {
        roleService.update(id, request);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "角色管理", action = "删除角色")
    @PreAuthorize("hasAuthority('system:role:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        roleService.delete(id);
        return Result.ok();
    }

    @GetMapping("/{id}/menus")
    @PreAuthorize("hasAnyAuthority('system:role:list', 'system:role:menu')")
    public Result<List<Long>> menuIds(@PathVariable Long id) {
        return Result.ok(roleService.menuIds(id));
    }

    @GetMapping("/{id}/authorization")
    @PreAuthorize("hasAnyAuthority('system:auth:list', 'system:role:list')")
    public Result<cn.com.css.system.dto.RoleAuthorizationVO> authorization(@PathVariable Long id) {
        return Result.ok(roleService.authorization(id));
    }

    @PutMapping("/{id}/authorization")
    @AuditLog(module = "角色授权", action = "保存角色授权")
    @PreAuthorize("hasAuthority('system:auth:save')")
    public Result<Void> saveAuthorization(@PathVariable Long id,
                                          @RequestBody cn.com.css.system.dto.RoleAuthorizationRequest request) {
        roleService.saveAuthorization(id, request);
        return Result.ok();
    }

    @PutMapping("/{id}/menus")
    @AuditLog(module = "角色管理", action = "配置角色菜单")
    @PreAuthorize("hasAuthority('system:role:menu')")
    public Result<Void> saveMenus(@PathVariable Long id, @RequestBody List<Long> menuIds) {
        roleService.saveMenus(id, menuIds);
        return Result.ok();
    }
}
