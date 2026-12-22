package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ProjectArchiveVO;
import cn.com.css.biz.dto.ProjectBatchDeleteRequest;
import cn.com.css.biz.dto.ProjectDeleteResultVO;
import cn.com.css.biz.dto.ProjectImportRequest;
import cn.com.css.biz.dto.ProjectImportResultVO;
import cn.com.css.biz.dto.ProjectImportRow;
import cn.com.css.biz.dto.ProjectOptionsVO;
import cn.com.css.biz.dto.ProjectVO;
import cn.com.css.biz.dto.ProjectMemberSaveRequest;
import cn.com.css.biz.dto.ProjectMemberVO;
import cn.com.css.biz.entity.BizProjectCandidate;
import cn.com.css.biz.service.ProjectMemberService;
import cn.com.css.biz.service.ProjectService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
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
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;
    private final ProjectMemberService projectMemberService;

    @GetMapping("/member-candidates")
    @PreAuthorize("hasAuthority('project:member')")
    public Result<List<ProjectMemberVO>> memberCandidates(@RequestParam(required = false) String keyword) {
        return Result.ok(projectMemberService.candidates(keyword));
    }

    @GetMapping("/{id}/members")
    @PreAuthorize("hasAuthority('project:member')")
    public Result<List<ProjectMemberVO>> members(@PathVariable Long id) {
        return Result.ok(projectMemberService.list(id));
    }

    @PutMapping("/{id}/members")
    @AuditLog(module = "项目管理", action = "配置项目成员")
    @PreAuthorize("hasAuthority('project:member')")
    public Result<List<ProjectMemberVO>> saveMembers(@PathVariable Long id,
                                                     @RequestBody ProjectMemberSaveRequest request) {
        return Result.ok(projectMemberService.save(id, request));
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('task:list', 'task:create', 'task:update')")
    public Result<PageResult<ProjectVO>> page(PageQuery query,
                                              @RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String region,
                                              @RequestParam(required = false) String regionCode,
                                              @RequestParam(required = false) String batch,
                                              @RequestParam(required = false) String unit,
                                              @RequestParam(required = false) String projectType,
                                              @RequestParam(required = false) String fundField) {
        return Result.ok(projectService.page(query, keyword, region, regionCode, batch, unit,
                projectType, fundField));
    }

    @GetMapping("/options")
    @PreAuthorize("hasAnyAuthority('task:list', 'task:create', 'task:update')")
    public Result<ProjectOptionsVO> options() {
        return Result.ok(projectService.options());
    }

    @GetMapping("/candidates")
    @PreAuthorize("hasAnyAuthority('task:list', 'task:create', 'task:update')")
    public Result<List<BizProjectCandidate>> candidates() {
        return Result.ok(projectService.candidates());
    }

    @GetMapping("/{id}/archive")
    @PreAuthorize("hasAnyAuthority('task:list', 'task:create', 'task:update', 'exec:list', 'review:workbench')")
    public Result<ProjectArchiveVO> archive(@PathVariable Long id) {
        return Result.ok(projectService.archive(id));
    }

    @PostMapping("/import")
    @AuditLog(module = "项目管理", action = "导入项目")
    @PreAuthorize("hasAuthority('project:import')")
    public Result<ProjectImportResultVO> importProjects(@Valid @RequestBody ProjectImportRequest request) {
        return Result.ok(projectService.importProjects(request));
    }

    @PostMapping("/import/excel")
    @PreAuthorize("hasAuthority('project:import')")
    public Result<List<ProjectImportRow>> parseExcel(@RequestParam("file") MultipartFile file) {
        return Result.ok(projectService.parseExcel(file));
    }

    @DeleteMapping("/batch")
    @AuditLog(module = "项目管理", action = "删除项目")
    @PreAuthorize("hasAuthority('project:delete')")
    public Result<ProjectDeleteResultVO> deleteBatch(@RequestBody ProjectBatchDeleteRequest request) {
        return Result.ok(projectService.deleteBatch(request.getIds()));
    }
}
