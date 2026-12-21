package cn.com.css.biz.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.biz.dto.ConclusionConfigVO;
import cn.com.css.biz.dto.ConclusionPreviewRequest;
import cn.com.css.biz.dto.ConclusionPreviewVO;
import cn.com.css.biz.dto.ConclusionSaveRequest;
import cn.com.css.biz.service.ConclusionService;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rule/conclusions")
@RequiredArgsConstructor
public class RuleConclusionController {

    private final ConclusionService conclusionService;

    @GetMapping("/config")
    @PreAuthorize("hasAuthority('rule:conclusion')")
    public Result<ConclusionConfigVO> config() {
        return Result.ok(conclusionService.config());
    }

    @PutMapping("/config")
    @AuditLog(module = "规则库", action = "保存结论配置")
    @PreAuthorize("hasAuthority('rule:conclusion:save')")
    public Result<ConclusionConfigVO> save(@RequestBody ConclusionSaveRequest request) {
        return Result.ok(conclusionService.save(request == null ? null : request.getConfig(),
                CurrentUserHolder.get().getRealName()));
    }

    @PostMapping("/preview")
    @PreAuthorize("hasAuthority('rule:conclusion')")
    public Result<ConclusionPreviewVO> preview(@RequestBody ConclusionPreviewRequest request) {
        return Result.ok(conclusionService.preview(request));
    }
}
