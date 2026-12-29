package cn.com.css.biz.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.biz.dto.IndicatorImportPreviewVO;
import cn.com.css.biz.dto.IndicatorImportRow;
import cn.com.css.biz.dto.IndicatorMoveRequest;
import cn.com.css.biz.dto.IndicatorOptionVO;
import cn.com.css.biz.dto.IndicatorPromptPolishRequest;
import cn.com.css.biz.dto.IndicatorSaveRequest;
import cn.com.css.biz.dto.IndicatorTestRequest;
import cn.com.css.biz.dto.IndicatorTestResultVO;
import cn.com.css.biz.dto.IndicatorTreeVO;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.service.IndicatorPromptService;
import cn.com.css.biz.service.IndicatorService;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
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
@RequestMapping("/api/indicator")
@RequiredArgsConstructor
public class IndicatorController {

    private final IndicatorService indicatorService;
    private final IndicatorPromptService indicatorPromptService;

    @GetMapping("/tree")
    @PreAuthorize("hasAuthority('indicator:list')")
    public Result<IndicatorTreeVO> tree(@RequestParam(required = false) String category,
                                        @RequestParam(required = false) String keyword) {
        return Result.ok(indicatorService.tree(category, keyword));
    }

    @GetMapping("/options")
    @PreAuthorize("hasAnyAuthority('indicator:list','indicator:syn')")
    public Result<List<IndicatorOptionVO>> options() {
        return Result.ok(indicatorService.options());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('indicator:list')")
    public Result<BizIndicator> detail(@PathVariable Long id) {
        return Result.ok(indicatorService.get(id));
    }

    @PostMapping
    @AuditLog(module = "指标库", action = "新增指标")
    @PreAuthorize("hasAuthority('indicator:create')")
    public Result<BizIndicator> create(@Valid @RequestBody IndicatorSaveRequest request) {
        return Result.ok(indicatorService.create(request, CurrentUserHolder.get().getRealName()));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "指标库", action = "修改指标配置")
    @PreAuthorize("hasAuthority('indicator:update')")
    public Result<BizIndicator> update(@PathVariable Long id, @Valid @RequestBody IndicatorSaveRequest request) {
        return Result.ok(indicatorService.update(id, request, CurrentUserHolder.get().getRealName()));
    }

    @PutMapping("/{id}/status")
    @AuditLog(module = "指标库", action = "启用停用指标")
    @PreAuthorize("hasAuthority('indicator:status')")
    public Result<BizIndicator> updateStatus(@PathVariable Long id, @RequestParam String status) {
        return Result.ok(indicatorService.updateStatus(id, status, CurrentUserHolder.get().getRealName()));
    }

    @PostMapping("/{id}/move")
    @AuditLog(module = "指标库", action = "调整指标归属")
    @PreAuthorize("hasAuthority('indicator:move')")
    public Result<BizIndicator> move(@PathVariable Long id, @Valid @RequestBody IndicatorMoveRequest request) {
        return Result.ok(indicatorService.move(id, request, CurrentUserHolder.get().getRealName()));
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "指标库", action = "删除指标")
    @PreAuthorize("hasAuthority('indicator:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        indicatorService.delete(id);
        return Result.ok();
    }

    @GetMapping("/import/template")
    @PreAuthorize("hasAuthority('indicator:import')")
    public ResponseEntity<byte[]> importTemplate() {
        String fileName = URLEncoder.encode("指标导入模板.xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(indicatorService.importTemplate());
    }

    @PostMapping("/import/preview")
    @AuditLog(module = "指标库", action = "解析指标导入文件")
    @PreAuthorize("hasAuthority('indicator:import')")
    public Result<IndicatorImportPreviewVO> importPreview(@RequestParam("file") MultipartFile file) {
        return Result.ok(indicatorService.importPreview(file));
    }

    @PostMapping("/import/confirm")
    @AuditLog(module = "指标库", action = "导入指标")
    @PreAuthorize("hasAuthority('indicator:import')")
    public Result<Integer> importConfirm(@RequestBody List<IndicatorImportRow> rows) {
        return Result.ok(indicatorService.importConfirm(rows, CurrentUserHolder.get().getRealName()));
    }

    @PostMapping("/{id}/test")
    @PreAuthorize("hasAuthority('indicator:test')")
    public Result<IndicatorTestResultVO> test(@PathVariable Long id,
                                              @RequestBody(required = false) IndicatorTestRequest request) {
        return Result.ok(indicatorService.test(id, request));
    }

    @PostMapping(value = "/{id}/test-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @AuditLog(module = "指标库", action = "上传本地材料试提取")
    @PreAuthorize("hasAuthority('indicator:test')")
    public Result<IndicatorTestResultVO> testFile(@PathVariable Long id,
                                                  @RequestParam("file") MultipartFile file,
                                                  @RequestParam(value = "promptExtract", required = false)
                                                  String promptExtract) {
        // 将页面当前填写的 AI 指标提取提示词透传给试提取，作为本次提取要求
        return Result.ok(indicatorService.testUpload(id, file, promptExtract));
    }

    @PostMapping("/{id}/polish-prompt")
    @AuditLog(module = "指标库", action = "AI美化指标提示词")
    @PreAuthorize("hasAuthority('indicator:update')")
    public Result<String> polishPrompt(@PathVariable Long id,
                                       @RequestBody(required = false) IndicatorPromptPolishRequest request) {
        // 将页面当前提示词与指标信息交给模型生成或润色，结果由前端确认后回填
        return Result.ok(indicatorPromptService.beautify(id, request));
    }
}
