package cn.com.css.open.service;

/**
 * 开放接口限流器（T11-13）：按「窗口键」累加计数并返回当前窗口已用次数。
 */
public interface OpenApiRateLimiter {

    /**
     * 累加一次调用计数。
     *
     * @param key           限流键，已包含应用与窗口序号
     * @param windowSeconds 窗口长度，用于设置键过期
     * @return 当前窗口累计次数
     */
    long increment(String key, int windowSeconds);
}
