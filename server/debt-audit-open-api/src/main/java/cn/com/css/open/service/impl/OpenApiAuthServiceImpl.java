package cn.com.css.open.service.impl;

import cn.com.css.common.tenant.TenantContext;
import cn.com.css.open.dto.OpenTokenRequest;
import cn.com.css.open.dto.OpenTokenVO;
import cn.com.css.open.entity.SysOpenApp;
import cn.com.css.open.service.OpenApiAuthService;
import cn.com.css.open.service.OpenApiLogService;
import cn.com.css.open.excepiton.OpenApiUnauthorizedException;
import cn.com.css.open.service.OpenAppService;
import cn.com.css.open.service.OpenTokenService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * {@link OpenApiAuthService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class OpenApiAuthServiceImpl implements OpenApiAuthService {

    private final OpenAppService appService;
    private final OpenTokenService tokenService;
    private final OpenApiLogService logService;

    @Override
    public OpenTokenVO issueToken(OpenTokenRequest request) {
        SysOpenApp app = appService.findByKey(request.getAppKey().trim());
        if (app == null || !appService.matchesSecret(app, request.getAppSecret())) {
            throw new OpenApiUnauthorizedException("应用凭据无效");
        }
        if (app.getStatus() == null || app.getStatus() != SysOpenApp.STATUS_ENABLED) {
            throw new OpenApiUnauthorizedException("应用凭据无效");
        }
        long tenantId = app.getTenantId() == null ? TenantContext.DEFAULT_TENANT_ID : app.getTenantId();
        OpenTokenService.IssuedToken issued = tokenService.issue(app.getAppKey(), tenantId);
        appService.touchAccess(app);
        logService.cleanExpired();
        return new OpenTokenVO(issued.accessToken(), "Bearer", issued.expiresIn(), app.getAppKey(), tenantId);
    }
}
