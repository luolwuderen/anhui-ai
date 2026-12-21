package cn.com.css.auth;

/**
 * 租户解析（T11-12）：由业务模块实现，负责校验切换权限与租户可用状态。
 */
public interface TenantResolver {

    /**
     * 解析当前请求生效的租户。
     *
     * @param user           当前登录用户
     * @param headerTenantId 请求头 X-Tenant-Id，可为空
     * @return 生效租户 id
     */
    Long resolveTenant(LoginUser user, String headerTenantId);
}
