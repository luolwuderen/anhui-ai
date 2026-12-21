package cn.com.css.biz.controller;

import cn.com.css.biz.dto.AiServiceSaveRequest;
import cn.com.css.biz.dto.AiServiceTestVO;
import cn.com.css.biz.dto.AiServiceVO;
import cn.com.css.biz.service.AiServiceConfigService;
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

import java.util.List;

/**
 * AI 服务配置：文档解析（OCR）/ 解析小模型 / 文本向量。
 * 密钥只写不读（返回掩码）；保存与连通性测试均带权限校验与审计留痕。
 */
@RestController
@RequestMapping("/api/ai/services")
@RequiredArgsConstructor
public class AiServiceConfigController {

    private final AiServiceConfigService serviceConfigService;

    @GetMapping
    @PreAuthorize("hasAuthority('ai:service:view')")
    public Result<List<AiServiceVO>> overview() {
        return Result.ok(serviceConfigService.overview());
    }

    @PutMapping("/{code}")
    @AuditLog(module = "AI 服务配置", action = "保存服务配置")
    @PreAuthorize("hasAuthority('ai:service:manage')")
    public Result<AiServiceVO> save(@PathVariable String code,
                                    @RequestBody AiServiceSaveRequest request) {
        return Result.ok(serviceConfigService.save(code, request));
    }

    @PostMapping("/{code}/test")
    @AuditLog(module = "AI 服务配置", action = "测试服务连通性")
    @PreAuthorize("hasAuthority('ai:service:manage')")
    public Result<AiServiceTestVO> test(@PathVariable String code) {
        return Result.ok(serviceConfigService.test(code));
    }
}
