package cn.com.css.system.audit.component;

import cn.com.css.auth.LoginUser;
import cn.com.css.auth.TenantResolver;
import cn.com.css.common.exception.BizException;
import cn.com.css.common.tenant.TenantContext;
import cn.com.css.system.entity.SysTenant;
import cn.com.css.system.mapper.SysTenantMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 租户解析（T11-12）：默认使用账号归属租户；
 * 仅持有 system:tenant:switch 的平台管理员可通过 X-Tenant-Id 切换，且目标租户必须启用。
 */
@Component
@RequiredArgsConstructor
public class DbTenantResolver implements TenantResolver {

    public static final String SWITCH_PERMISSION = "system:tenant:switch";

    private final SysTenantMapper tenantMapper;

    @Override
    public Long resolveTenant(LoginUser user, String headerTenantId) {
        Long own = user.getTenantId() == null ? TenantContext.DEFAULT_TENANT_ID : user.getTenantId();
        if (headerTenantId == null || headerTenantId.isBlank()) {
            return own;
        }
        long requested;
        try {
            requested = Long.parseLong(headerTenantId.trim());
        } catch (NumberFormatException e) {
            return own;
        }
        if (requested == own) {
            return own;
        }
        // 无切换权限时忽略请求头，避免伪造租户越权读取
        if (user.getPerms() == null || !user.getPerms().contains(SWITCH_PERMISSION)) {
            return own;
        }
        SysTenant tenant = tenantMapper.selectById(requested);
        if (tenant == null || !Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new BizException("目标租户不存在或已停用");
        }
        return requested;
    }
}
