package cn.com.css.biz.controller;

import cn.com.css.biz.dto.AiProviderActiveRequest;
import cn.com.css.biz.dto.AiProviderOverviewVO;
import cn.com.css.biz.dto.AiProviderSaveRequest;
import cn.com.css.biz.dto.AiProviderTestVO;
import cn.com.css.biz.dto.AiProviderVO;
import cn.com.css.biz.dto.AiSceneRouteSaveRequest;
import cn.com.css.biz.service.AiProviderService;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * 模型接入：DeepSeek / Qwen 供应商配置、全局与场景切换、连通性测试。
 * 密钥只写不读（返回掩码）；所有写操作带权限校验与审计留痕。
 */
@RestController
@RequestMapping("/api/ai/providers")
@RequiredArgsConstructor
public class AiProviderController {

    private final AiProviderService providerService;

    @GetMapping
    @PreAuthorize("hasAuthority('ai:model:view')")
    public Result<AiProviderOverviewVO> overview() {
        return Result.ok(providerService.overview());
    }

    @PutMapping("/{code}")
    @AuditLog(module = "模型接入", action = "保存供应商配置")
    @PreAuthorize("hasAuthority('ai:model:manage')")
    public Result<AiProviderVO> save(@PathVariable String code,
                                     @RequestBody AiProviderSaveRequest request) {
        return Result.ok(providerService.save(code, request));
    }

    @PutMapping("/active")
    @AuditLog(module = "模型接入", action = "切换默认供应商")
    @PreAuthorize("hasAuthority('ai:model:manage')")
    public Result<Void> switchActive(@RequestBody AiProviderActiveRequest request) {
        providerService.switchActive(request.getProvider());
        return Result.ok();
    }

    @PutMapping("/scenes")
    @AuditLog(module = "模型接入", action = "保存场景供应商路由")
    @PreAuthorize("hasAuthority('ai:model:manage')")
    public Result<Void> saveScenes(@RequestBody AiSceneRouteSaveRequest request) {
        providerService.saveScenes(request.getRoutes());
        return Result.ok();
    }

    @PostMapping("/{code}/test")
    @AuditLog(module = "模型接入", action = "测试模型连通性")
    @PreAuthorize("hasAuthority('ai:model:manage')")
    public Result<AiProviderTestVO> test(@PathVariable String code) {
        return Result.ok(providerService.test(code));
    }
}
