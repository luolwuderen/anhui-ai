package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ReportTemplateCreateRequest;
import cn.com.css.biz.dto.ReportTemplateRenameRequest;
import cn.com.css.biz.dto.ReportTemplateSaveRequest;
import cn.com.css.biz.dto.ReportTemplateVO;
import cn.com.css.biz.dto.ReportTemplateVersionVO;
import cn.com.css.biz.service.ReportTemplateService;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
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
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/report-templates")
@RequiredArgsConstructor
public class ReportTemplateController {

    private final ReportTemplateService templateService;

    @GetMapping
    @PreAuthorize("hasAuthority('report:template')")
    public Result<List<ReportTemplateVO>> list() {
        return Result.ok(templateService.list());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('report:template')")
    public Result<ReportTemplateVO> detail(@PathVariable Long id) {
        return Result.ok(templateService.detail(id));
    }

    @PostMapping
    @AuditLog(module = "报告模板", action = "新建模板")
    @PreAuthorize("hasAuthority('report:template:create')")
    public Result<ReportTemplateVO> create(@RequestBody ReportTemplateCreateRequest request) {
        return Result.ok(templateService.create(request));
    }

    @PutMapping("/{id}/rename")
    @AuditLog(module = "报告模板", action = "重命名模板")
    @PreAuthorize("hasAuthority('report:template:save')")
    public Result<ReportTemplateVO> rename(@PathVariable Long id,
                                           @RequestBody ReportTemplateRenameRequest request) {
        return Result.ok(templateService.rename(id, request));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "报告模板", action = "保存模板")
    @PreAuthorize("hasAuthority('report:template:save')")
    public Result<ReportTemplateVO> save(@PathVariable Long id,
                                         @RequestBody ReportTemplateSaveRequest request) {
        return Result.ok(templateService.save(id, request));
    }

    @GetMapping("/{id}/versions")
    @PreAuthorize("hasAuthority('report:template')")
    public Result<List<ReportTemplateVersionVO>> versions(@PathVariable Long id) {
        return Result.ok(templateService.versions(id));
    }

    @PostMapping("/{id}/versions/{versionId}/rollback")
    @AuditLog(module = "报告模板", action = "回溯模板版本")
    @PreAuthorize("hasAuthority('report:template:save')")
    public Result<ReportTemplateVO> rollback(@PathVariable Long id, @PathVariable Long versionId) {
        return Result.ok(templateService.rollback(id, versionId));
    }

    @PostMapping("/import")
    @AuditLog(module = "报告模板", action = "导入模板文件")
    @PreAuthorize("hasAuthority('report:template:save')")
    public Result<Map<String, String>> importTemplate(@RequestParam("file") MultipartFile file) {
        return Result.ok(Map.of("contentHtml", templateService.importContent(file)));
    }
}
