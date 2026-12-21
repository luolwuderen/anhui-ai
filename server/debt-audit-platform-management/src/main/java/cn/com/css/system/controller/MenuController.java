package cn.com.css.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import cn.com.css.system.dto.MenuBatchRequest;
import cn.com.css.system.dto.MenuDetailVO;
import cn.com.css.system.dto.MenuImportPreviewVO;
import cn.com.css.system.dto.MenuImportResultVO;
import cn.com.css.system.dto.MenuNode;
import cn.com.css.system.dto.MenuPermAuditVO;
import cn.com.css.system.dto.MenuRequest;
import cn.com.css.system.entity.SysAuditLog;
import cn.com.css.system.mapper.SysAuditLogMapper;
import cn.com.css.system.service.MenuPermAuditService;
import cn.com.css.system.service.MenuService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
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
@RequestMapping("/api/system/menus")
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;
    private final MenuPermAuditService permAuditService;
    private final SysAuditLogMapper auditLogMapper;

    @GetMapping
    @PreAuthorize("hasAuthority('system:menu:list')")
    public Result<List<MenuNode>> tree() {
        return Result.ok(menuService.treeAll());
    }

    @PostMapping
    @AuditLog(module = "菜单管理", action = "新建菜单")
    @PreAuthorize("hasAuthority('system:menu:create')")
    public Result<Long> create(@Valid @RequestBody MenuRequest request) {
        return Result.ok(menuService.create(request));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "菜单管理", action = "修改菜单")
    @PreAuthorize("hasAuthority('system:menu:update')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody MenuRequest request) {
        menuService.update(id, request);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "菜单管理", action = "删除菜单")
    @PreAuthorize("hasAuthority('system:menu:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        menuService.delete(id);
        return Result.ok();
    }

    @PostMapping("/{id}/copy")
    @AuditLog(module = "菜单管理", action = "复制菜单")
    @PreAuthorize("hasAuthority('system:menu:copy')")
    public Result<Long> copy(@PathVariable Long id) {
        return Result.ok(menuService.copy(id));
    }

    @GetMapping("/{id}/detail")
    @PreAuthorize("hasAuthority('system:menu:list')")
    public Result<MenuDetailVO> detail(@PathVariable Long id) {
        return Result.ok(menuService.detail(id));
    }

    @GetMapping("/preview")
    @PreAuthorize("hasAuthority('system:menu:list')")
    public Result<List<MenuNode>> preview(@RequestParam Long roleId) {
        return Result.ok(menuService.previewByRole(roleId));
    }

    @PostMapping("/import/preview")
    @AuditLog(module = "菜单管理", action = "预检菜单导入")
    @PreAuthorize("hasAuthority('system:menu:import')")
    public Result<MenuImportPreviewVO> previewImport(@RequestParam("file") MultipartFile file) {
        return Result.ok(menuService.previewImport(file));
    }

    @GetMapping("/perm-audit")
    @PreAuthorize("hasAuthority('system:menu:audit')")
    public Result<MenuPermAuditVO> permAudit() {
        return Result.ok(permAuditService.audit());
    }

    @PutMapping("/batch/status")
    @AuditLog(module = "菜单管理", action = "批量变更菜单状态")
    @PreAuthorize("hasAuthority('system:menu:batch')")
    public Result<Void> batchStatus(@RequestBody MenuBatchRequest request) {
        menuService.batchStatus(request.getIds(), request.getStatus());
        return Result.ok();
    }

    @DeleteMapping("/batch")
    @AuditLog(module = "菜单管理", action = "批量删除菜单")
    @PreAuthorize("hasAuthority('system:menu:delete')")
    public Result<Void> batchDelete(@RequestBody MenuBatchRequest request) {
        menuService.batchDelete(request.getIds());
        return Result.ok();
    }

    @GetMapping("/history")
    @PreAuthorize("hasAuthority('system:menu:history')")
    public Result<PageResult<SysAuditLog>> history(PageQuery query,
                                                   @RequestParam(required = false) String keyword) {
        IPage<SysAuditLog> page = auditLogMapper.selectPage(
                new Page<>(query.safePageNum(), query.safePageSize()),
                new LambdaQueryWrapper<SysAuditLog>()
                        .eq(SysAuditLog::getModule, "菜单管理")
                        .and(StringUtils.hasText(keyword), wrapper -> wrapper
                                .like(SysAuditLog::getAction, keyword)
                                .or().like(SysAuditLog::getUsername, keyword))
                        .orderByDesc(SysAuditLog::getId));
        return Result.ok(PageResult.of(page.getTotal(), page.getRecords()));
    }

    @GetMapping("/export")
    @AuditLog(module = "菜单管理", action = "导出菜单配置")
    @PreAuthorize("hasAuthority('system:menu:export')")
    public ResponseEntity<byte[]> export() {
        String fileName = URLEncoder.encode("菜单配置.json", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.APPLICATION_JSON)
                .body(menuService.exportJson().getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/import")
    @AuditLog(module = "菜单管理", action = "导入菜单配置")
    @PreAuthorize("hasAuthority('system:menu:import')")
    public Result<MenuImportResultVO> importMenus(@RequestParam("file") MultipartFile file) {
        return Result.ok(menuService.importJson(file));
    }
}
