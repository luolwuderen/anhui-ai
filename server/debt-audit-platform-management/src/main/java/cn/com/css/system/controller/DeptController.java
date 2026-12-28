package cn.com.css.system.controller;

import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import cn.com.css.system.dto.DeptOverviewVO;
import cn.com.css.system.dto.DeptRequest;
import cn.com.css.system.dto.DeptSealLogVO;
import cn.com.css.system.entity.SysDept;
import cn.com.css.system.service.DeptService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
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

import java.util.List;
import java.util.Locale;

/**
 * 组织机构（机关 → 部门）：用户管理页左侧树与部门清单的维护入口。
 */
@RestController
@RequestMapping("/api/system/depts")
@RequiredArgsConstructor
public class DeptController {

    private final DeptService deptService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('system:user:list', 'system:user:create')")
    public Result<List<SysDept>> list() {
        return Result.ok(deptService.list());
    }

    @GetMapping("/overview")
    @PreAuthorize("hasAnyAuthority('system:user:list', 'system:user:create')")
    public Result<List<DeptOverviewVO>> overview() {
        return Result.ok(deptService.overview());
    }

    @PostMapping
    @AuditLog(module = "用户管理", action = "新建组织机构")
    @PreAuthorize("hasAuthority('system:dept:create')")
    public Result<Long> create(@Valid @RequestBody DeptRequest request) {
        return Result.ok(deptService.create(request));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "用户管理", action = "修改组织机构")
    @PreAuthorize("hasAuthority('system:dept:update')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody DeptRequest request) {
        deptService.update(id, request);
        return Result.ok();
    }

    @PutMapping("/{id}/status")
    @AuditLog(module = "用户管理", action = "变更组织机构状态")
    @PreAuthorize("hasAuthority('system:dept:update')")
    public Result<Void> changeStatus(@PathVariable Long id, @RequestParam Integer status) {
        deptService.changeStatus(id, status);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "用户管理", action = "删除组织机构")
    @PreAuthorize("hasAuthority('system:dept:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        deptService.delete(id);
        return Result.ok();
    }

    /**
     * 上传部门印章：落盘文件系统，返回相对路径（库中 seal_url 同步更新）。
     */
    @PostMapping("/{id}/seal")
    @AuditLog(module = "用户管理", action = "上传部门印章")
    @PreAuthorize("hasAuthority('system:dept:update')")
    public Result<String> uploadSeal(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return Result.ok(deptService.uploadSeal(id, file));
    }

    /**
     * 查看部门印章：经鉴权后输出图片流，前端以 blob 方式预览。
     */
    @GetMapping("/{id}/seal")
    @PreAuthorize("hasAnyAuthority('system:user:list', 'system:dept:update')")
    public ResponseEntity<Resource> seal(@PathVariable Long id) {
        DeptService.SealFile file = deptService.readSeal(id);
        String relative = file.relative().toLowerCase(Locale.ROOT);
        MediaType mediaType = relative.endsWith(".png") ? MediaType.IMAGE_PNG
                : relative.endsWith(".webp") ? MediaType.parseMediaType("image/webp")
                : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(mediaType)
                .body(new FileSystemResource(file.path()));
    }

    @GetMapping("/{id}/seal/logs")
    @PreAuthorize("hasAnyAuthority('system:user:list', 'system:dept:update')")
    public Result<List<DeptSealLogVO>> sealLogs(@PathVariable Long id) {
        return Result.ok(deptService.listSealLogs(id));
    }

    @DeleteMapping("/{id}/seal")
    @AuditLog(module = "用户管理", action = "删除部门印章")
    @PreAuthorize("hasAuthority('system:dept:update')")
    public Result<Void> removeSeal(@PathVariable Long id) {
        deptService.removeSeal(id);
        return Result.ok();
    }
}
