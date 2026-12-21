package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ProjectMaterialRequest;
import cn.com.css.biz.dto.ProjectMaterialVO;
import cn.com.css.biz.service.ProjectMaterialService;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

/** 项目申报材料：登记材料、标记上传状态，必传材料补齐时触发任务自动执行事件。 */
@RestController
@RequestMapping("/api/projects/{id}/materials")
@RequiredArgsConstructor
public class ProjectMaterialController {

    private final ProjectMaterialService projectMaterialService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('project:list', 'task:list', 'task:create', 'task:update',"
            + " 'exec:list', 'review:workbench')")
    public Result<ProjectMaterialVO> materials(@PathVariable Long id) {
        return Result.ok(projectMaterialService.materials(id));
    }

    @PostMapping
    @AuditLog(module = "项目管理", action = "登记申报材料")
    @PreAuthorize("hasAuthority('project:import')")
    public Result<ProjectMaterialVO> add(@PathVariable Long id, @Valid @RequestBody ProjectMaterialRequest request) {
        return Result.ok(projectMaterialService.add(id, request.getFileName(), request.getFileSize(),
                request.getRequiredFlag()));
    }

    @PutMapping("/{fileId}")
    @AuditLog(module = "项目管理", action = "更新材料上传状态")
    @PreAuthorize("hasAuthority('project:import')")
    public Result<ProjectMaterialVO> markUploaded(@PathVariable Long id, @PathVariable Long fileId,
                                                  @RequestParam boolean uploaded) {
        return Result.ok(projectMaterialService.markUploaded(id, fileId, uploaded));
    }

    @DeleteMapping("/{fileId}")
    @AuditLog(module = "项目管理", action = "删除申报材料")
    @PreAuthorize("hasAuthority('project:import')")
    public Result<ProjectMaterialVO> remove(@PathVariable Long id, @PathVariable Long fileId) {
        return Result.ok(projectMaterialService.remove(id, fileId));
    }
}
