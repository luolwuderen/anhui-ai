package cn.com.css.system.controller;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import cn.com.css.system.dto.BatchDeptRequest;
import cn.com.css.system.dto.BatchRoleRequest;
import cn.com.css.system.dto.BatchUserRequest;
import cn.com.css.system.dto.CreateUserRequest;
import cn.com.css.system.dto.ImportPreviewVO;
import cn.com.css.system.dto.ImportResultVO;
import cn.com.css.system.dto.UpdateUserRequest;
import cn.com.css.system.dto.UserDetailVO;
import cn.com.css.system.dto.UserHealthSummaryVO;
import cn.com.css.system.dto.UserPermissionDiffVO;
import cn.com.css.system.dto.UserPermissionVO;
import cn.com.css.system.dto.UserTimelineVO;
import cn.com.css.system.dto.UserVO;
import cn.com.css.system.entity.SysAuditLog;
import cn.com.css.system.entity.SysGrantLog;
import cn.com.css.system.entity.SysLoginLog;
import cn.com.css.system.service.UserBatchService;
import cn.com.css.system.service.UserCsvService;
import cn.com.css.system.service.UserService;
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

@RestController
@RequestMapping("/api/system/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final UserCsvService userCsvService;
    private final UserBatchService userBatchService;
    private final cn.com.css.system.service.SecurityPolicyService securityPolicyService;

    @GetMapping
    @PreAuthorize("hasAuthority('system:user:list')")
    public Result<PageResult<UserVO>> page(PageQuery query,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) Long deptId,
                                           @RequestParam(required = false) Integer status,
                                           @RequestParam(required = false) Long roleId,
                                           @RequestParam(required = false) String sortField,
                                           @RequestParam(required = false) String sortOrder) {
        return Result.ok(userService.page(query, keyword, deptId, status, roleId, sortField, sortOrder));
    }

    @GetMapping("/permission-diff")
    @PreAuthorize("hasAuthority('system:user:list')")
    public Result<UserPermissionDiffVO> permissionDiff(@RequestParam Long leftId, @RequestParam Long rightId) {
        return Result.ok(userService.permissionDiff(leftId, rightId));
    }

    @PostMapping
    @AuditLog(module = "用户管理", action = "新建用户")
    @PreAuthorize("hasAuthority('system:user:create')")
    public Result<Void> create(@Valid @RequestBody CreateUserRequest request) {
        userService.create(request);
        return Result.ok();
    }

    @PutMapping("/{id}")
    @AuditLog(module = "用户管理", action = "修改用户资料")
    @PreAuthorize("hasAuthority('system:user:update')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest request) {
        userService.updateProfile(id, request);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "用户管理", action = "删除账号")
    @PreAuthorize("hasAuthority('system:user:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return Result.ok();
    }

    @PutMapping("/batch/status")
    @AuditLog(module = "用户管理", action = "批量变更账号状态")
    @PreAuthorize("hasAuthority('system:user:status')")
    public Result<Void> batchStatus(@RequestBody BatchUserRequest request) {
        userService.batchStatus(request.getIds(), request.getStatus());
        return Result.ok();
    }

    @PostMapping("/batch/reset-password")
    @AuditLog(module = "用户管理", action = "批量重置口令")
    @PreAuthorize("hasAuthority('system:user:reset')")
    public Result<Void> batchResetPassword(@RequestBody BatchUserRequest request) {
        userService.batchResetPassword(request.getIds());
        return Result.ok();
    }

    @GetMapping("/health")
    @PreAuthorize("hasAuthority('system:user:list')")
    public Result<UserHealthSummaryVO> health(@RequestParam(defaultValue = "90") int inactiveDays) {
        return Result.ok(userService.health(inactiveDays));
    }

    @GetMapping("/{id}/timeline")
    @PreAuthorize("hasAuthority('system:user:list')")
    public Result<java.util.List<UserTimelineVO>> timeline(@PathVariable Long id) {
        return Result.ok(userService.timeline(id));
    }

    @GetMapping("/{id}/permissions")
    @PreAuthorize("hasAuthority('system:user:list')")
    public Result<UserPermissionVO> permissions(@PathVariable Long id) {
        return Result.ok(userService.permissions(id));
    }

    @GetMapping("/import-template")
    @AuditLog(module = "用户管理", action = "下载导入模板")
    @PreAuthorize("hasAuthority('system:user:create')")
    public ResponseEntity<byte[]> importTemplate() {
        String fileName = URLEncoder.encode("用户导入模板.xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(userCsvService.importTemplate());
    }

    @GetMapping("/{id}/detail")
    @PreAuthorize("hasAuthority('system:user:list')")
    public Result<UserDetailVO> detail(@PathVariable Long id) {
        return Result.ok(userService.detail(id));
    }

    @GetMapping("/{id}/grants")
    @PreAuthorize("hasAuthority('system:user:list')")
    public Result<PageResult<SysGrantLog>> grants(@PathVariable Long id, PageQuery query) {
        return Result.ok(userService.grantsPage(id, query));
    }

    @GetMapping("/{id}/logins")
    @PreAuthorize("hasAuthority('system:user:list')")
    public Result<PageResult<SysLoginLog>> logins(@PathVariable Long id, PageQuery query) {
        return Result.ok(userService.loginsPage(id, query));
    }

    @GetMapping("/{id}/audit-logs")
    @PreAuthorize("hasAuthority('system:user:list')")
    public Result<PageResult<SysAuditLog>> auditLogs(@PathVariable Long id, PageQuery query) {
        return Result.ok(userService.auditLogsPage(id, query));
    }

    @PostMapping("/{id}/force-password-change")
    @AuditLog(module = "用户管理", action = "强制修改口令")
    @PreAuthorize("hasAuthority('system:user:update')")
    public Result<Void> forcePasswordChange(@PathVariable Long id) {
        userService.forcePasswordChange(id);
        return Result.ok();
    }

    @PutMapping("/batch/dept")
    @AuditLog(module = "用户管理", action = "批量调整部门")
    @PreAuthorize("hasAuthority('system:user:update')")
    public Result<Void> batchDept(@RequestBody BatchDeptRequest request) {
        userBatchService.batchDept(request.getIds(), request.getDeptId());
        return Result.ok();
    }

    @PutMapping("/batch/role")
    @AuditLog(module = "用户管理", action = "批量分配角色")
    @PreAuthorize("hasAuthority('system:user:grant')")
    public Result<Void> batchRole(@RequestBody BatchRoleRequest request) {
        userBatchService.batchRole(request.getIds(), request.getRoleId());
        return Result.ok();
    }

    @GetMapping("/export-excel")
    @AuditLog(module = "用户管理", action = "导出用户 Excel")
    @PreAuthorize("hasAuthority('system:user:list')")
    public ResponseEntity<byte[]> exportExcel(@RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) Long deptId,
                                              @RequestParam(required = false) Integer status,
                                              @RequestParam(required = false) Long roleId,
                                              @RequestParam(required = false) String sortField,
                                              @RequestParam(required = false) String sortOrder) {
        String fileName = URLEncoder.encode("用户列表.xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(userCsvService.exportExcel(keyword, deptId, status, roleId, sortField, sortOrder));
    }

    @GetMapping("/export")
    @AuditLog(module = "用户管理", action = "导出用户")
    @PreAuthorize("hasAuthority('system:user:list')")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) Long deptId,
                                         @RequestParam(required = false) Integer status,
                                         @RequestParam(required = false) Long roleId,
                                         @RequestParam(required = false) String sortField,
                                         @RequestParam(required = false) String sortOrder) {
        String fileName = URLEncoder.encode("用户列表.csv", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(userCsvService.exportCsv(keyword, deptId, status, roleId, sortField, sortOrder)
                        .getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/import/preview")
    @PreAuthorize("hasAuthority('system:user:create')")
    public Result<ImportPreviewVO> previewImport(@RequestParam("file") MultipartFile file) {
        return Result.ok(userCsvService.previewImport(file));
    }

    @PostMapping("/import")
    @AuditLog(module = "用户管理", action = "批量导入用户")
    @PreAuthorize("hasAuthority('system:user:create')")
    public Result<ImportResultVO> importUsers(@RequestParam("file") MultipartFile file) {
        return Result.ok(userCsvService.importFile(file));
    }

    @PutMapping("/{id}/status")
    @AuditLog(module = "用户管理", action = "变更账号状态")
    @PreAuthorize("hasAuthority('system:user:status')")
    public Result<Void> changeStatus(@PathVariable Long id, @RequestParam Integer status) {
        userService.changeStatus(id, status);
        return Result.ok();
    }

    @PostMapping("/{id}/reset-password")
    @AuditLog(module = "用户管理", action = "重置口令")
    @PreAuthorize("hasAuthority('system:user:reset')")
    public Result<Void> resetPassword(@PathVariable Long id) {
        userService.resetPassword(id);
        return Result.ok();
    }

    @PutMapping("/{id}/grant")
    @AuditLog(module = "用户授权", action = "授予角色")
    @PreAuthorize("hasAuthority('system:user:grant')")
    public Result<Void> grantRole(@PathVariable Long id, @RequestParam Long roleId) {
        userService.grantRole(id, roleId);
        return Result.ok();
    }

    @GetMapping("/authorizations")
    @PreAuthorize("hasAnyAuthority('system:grant:list', 'system:user:list')")
    public Result<PageResult<cn.com.css.system.dto.UserAuthVO>> authorizations(
            PageQuery query,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long roleId,
            @RequestParam(defaultValue = "false") boolean onlyGranted) {
        return Result.ok(userService.authorizations(query, keyword, status, roleId, onlyGranted));
    }

    @PostMapping("/{id}/authorize")
    @AuditLog(module = "用户授权", action = "授予角色并留痕")
    @PreAuthorize("hasAuthority('system:grant:save')")
    public Result<Void> authorize(@PathVariable Long id,
                                  @Valid @RequestBody cn.com.css.system.dto.UserAuthorizeRequest request) {
        userService.authorize(id, request);
        return Result.ok();
    }

    @DeleteMapping("/{id}/grant")
    @AuditLog(module = "用户授权", action = "回收角色授权")
    @PreAuthorize("hasAuthority('system:grant:revoke')")
    public Result<Void> revokeGrant(@PathVariable Long id) {
        userService.revokeGrant(id);
        return Result.ok();
    }

    @PutMapping("/{id}/unlock")
    @AuditLog(module = "用户管理", action = "账号解锁")
    @PreAuthorize("hasAuthority('system:user:unlock')")
    public Result<Void> unlock(@PathVariable Long id, @RequestParam String reason) {
        securityPolicyService.unlock(id, reason, cn.com.css.auth.CurrentUserHolder.get().getUsername());
        return Result.ok();
    }
}
