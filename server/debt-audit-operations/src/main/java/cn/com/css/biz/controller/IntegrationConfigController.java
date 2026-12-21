package cn.com.css.biz.controller;

import cn.com.css.biz.dto.IntegrationConfigSaveRequest;
import cn.com.css.biz.dto.IntegrationConfigVO;
import cn.com.css.biz.dto.IntegrationTestVO;
import cn.com.css.biz.service.IntegrationConfigService;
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

/**
 * 一体化债务系统对接配置：查询、保存、连通性测试。
 * 密钥只写不读（返回掩码）；写操作带权限校验与审计留痕。
 */
@RestController
@RequestMapping("/api/sync/config")
@RequiredArgsConstructor
public class IntegrationConfigController {

    private final IntegrationConfigService configService;

    @GetMapping
    @PreAuthorize("hasAuthority('sync:list')")
    public Result<IntegrationConfigVO> overview() {
        return Result.ok(configService.overview());
    }

    @PutMapping
    @AuditLog(module = "数据对接", action = "保存对接配置")
    @PreAuthorize("hasAuthority('sync:config')")
    public Result<IntegrationConfigVO> save(@RequestBody IntegrationConfigSaveRequest request) {
        return Result.ok(configService.save(request));
    }

    @PostMapping("/test")
    @AuditLog(module = "数据对接", action = "测试对接连通性")
    @PreAuthorize("hasAuthority('sync:config')")
    public Result<IntegrationTestVO> test() {
        return Result.ok(configService.test());
    }
}
