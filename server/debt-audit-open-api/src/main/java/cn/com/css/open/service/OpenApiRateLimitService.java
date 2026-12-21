package cn.com.css.open.service;

import cn.com.css.open.entity.SysOpenApp;

/**
 * 开放接口限流（T11-13）：优先 Redis 分布式计数，异常时降级进程内固定窗口。
 *
 * <p>额度取应用自身配置，为空回落参数 {@code open.api.rate.limit.default}；
 * 窗口取参数 {@code open.api.rate.limit.window.seconds}（默认 60 秒，此时额度等价于 QPS）。
 * Redis 故障后进入冷却期，冷却期内直接走内存实现，避免每次请求都等待连接超时。
 */
public interface OpenApiRateLimitService {

    /** 限流结论：allowed=false 时由过滤器返回 429 与 Retry-After。 */
    public record RateLimitDecision(boolean allowed, int limit, int windowSeconds,
                                    long retryAfterSeconds, boolean degraded) {
    }

    RateLimitDecision acquire(SysOpenApp app);
}
