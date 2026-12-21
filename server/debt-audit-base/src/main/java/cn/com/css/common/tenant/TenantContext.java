package cn.com.css.common.tenant;

import java.util.function.Supplier;

/**
 * 租户上下文（T11-12）：同库多租户下，按线程记录当前租户，供 SQL 层自动追加 tenant_id 条件。
 *
 * <p>请求线程由租户过滤器写入；后台线程通过 {@link #runAs} 绑定记录所属租户。
 * {@link #platform(Supplier)} 用于跨租户扫描（如租户列表、缓存清理），此时不做租户过滤。
 */
public final class TenantContext {

    /** 默认租户：存量数据与平台管理员初始化数据均归属该租户。 */
    public static final long DEFAULT_TENANT_ID = 1L;

    private static final ThreadLocal<Long> TENANT = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> PLATFORM = new ThreadLocal<>();

    private TenantContext() {
    }

    /** 当前线程绑定的租户，未绑定时返回 null。 */
    public static Long get() {
        return TENANT.get();
    }

    /**
     * 当前生效租户：未绑定上下文时回落默认租户。
     * 回落仅影响未显式绑定租户的调用（登录、定时任务初始化等），不会读到其他租户的数据。
     */
    public static long currentTenantId() {
        Long tenantId = TENANT.get();
        return tenantId == null ? DEFAULT_TENANT_ID : tenantId;
    }

    public static void set(long tenantId) {
        TENANT.set(tenantId);
    }

    public static boolean isPlatform() {
        return Boolean.TRUE.equals(PLATFORM.get());
    }

    public static void clear() {
        TENANT.remove();
        PLATFORM.remove();
    }

    public static void runAs(long tenantId, Runnable action) {
        runAs(tenantId, () -> {
            action.run();
            return null;
        });
    }

    public static <T> T runAs(long tenantId, Supplier<T> action) {
        return with(tenantId, false, action);
    }

    /** 异步任务提交时传入的租户可能为空，为空则回落默认租户。 */
    public static void runAsNullable(Long tenantId, Runnable action) {
        runAs(tenantId == null ? DEFAULT_TENANT_ID : tenantId, action);
    }

    public static void platform(Runnable action) {
        platform(() -> {
            action.run();
            return null;
        });
    }

    /** 平台模式：跳过租户过滤，用于跨租户统计与后台全量扫描。 */
    public static <T> T platform(Supplier<T> action) {
        return with(null, true, action);
    }

    private static <T> T with(Long tenantId, boolean platform, Supplier<T> action) {
        Long previousTenant = TENANT.get();
        Boolean previousPlatform = PLATFORM.get();
        if (tenantId == null) {
            TENANT.remove();
        } else {
            TENANT.set(tenantId);
        }
        PLATFORM.set(platform);
        try {
            return action.get();
        } finally {
            if (previousTenant == null) {
                TENANT.remove();
            } else {
                TENANT.set(previousTenant);
            }
            if (previousPlatform == null) {
                PLATFORM.remove();
            } else {
                PLATFORM.set(previousPlatform);
            }
        }
    }
}
