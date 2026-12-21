package cn.com.css.open.service;

/**
 * 开放接口参数（T11-13）：令牌有效期、限流额度与窗口、调用日志保留天数。
 *
 * <p>参数落 sys_param（见 V62 迁移），运行时读取；缺失或非法回落内置默认并告警，越界按边界夹取。
 * 当前租户未覆盖时回落默认租户（由 {@link SysParamMapper#selectParams} 处理）。
 */
public interface OpenApiSettingService {

    public static final String KEY_TOKEN_EXPIRE_MINUTES = "open.api.token.expire.minutes";

    public static final String KEY_RATE_LIMIT_DEFAULT = "open.api.rate.limit.default";

    public static final String KEY_RATE_LIMIT_WINDOW = "open.api.rate.limit.window.seconds";

    public static final String KEY_LOG_RETENTION_DAYS = "open.api.log.retention.days";

    public static final int DEFAULT_TOKEN_EXPIRE_MINUTES = 30;

    public static final int DEFAULT_RATE_LIMIT = 60;

    public static final int DEFAULT_RATE_LIMIT_WINDOW_SECONDS = 60;

    public static final int DEFAULT_LOG_RETENTION_DAYS = 30;

    public static final int TOKEN_EXPIRE_MIN = 1;

    public static final int TOKEN_EXPIRE_MAX = 1440;

    public static final int RATE_LIMIT_MIN = 1;

    public static final int RATE_LIMIT_MAX = 10000;

    public static final int RATE_WINDOW_MIN = 1;

    public static final int RATE_WINDOW_MAX = 3600;

    public static final int LOG_RETENTION_MIN = 1;

    public static final int LOG_RETENTION_MAX = 365;

    /** 当前生效的开放接口参数。 */
    public record OpenApiSettings(int tokenExpireMinutes, int rateLimitDefault,
                                  int rateLimitWindowSeconds, int logRetentionDays) {
    }

    OpenApiSettings current();
}
