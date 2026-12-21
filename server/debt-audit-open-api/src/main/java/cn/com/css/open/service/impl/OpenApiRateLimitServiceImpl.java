package cn.com.css.open.service.impl;

import cn.com.css.open.entity.SysOpenApp;
import cn.com.css.open.limiter.InMemoryOpenApiRateLimiter;
import cn.com.css.open.service.OpenApiRateLimitService;
import cn.com.css.open.service.OpenApiSettingService;
import cn.com.css.open.limiter.RedisOpenApiRateLimiter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * {@link OpenApiRateLimitService} 的默认实现。
 */
@Service
public class OpenApiRateLimitServiceImpl implements OpenApiRateLimitService {

    private static final Logger log = LoggerFactory.getLogger(OpenApiRateLimitService.class);

    /** Redis 故障冷却期：期间不再尝试 Redis，避免请求被连接超时拖慢。 */
    private static final long REDIS_COOLDOWN_MS = 60_000L;

    private final OpenApiSettingService settingService;
    private final RedisOpenApiRateLimiter redisLimiter;
    private final InMemoryOpenApiRateLimiter memoryLimiter;
    private final boolean memoryOnly;

    private volatile long redisDownUntil;

    public OpenApiRateLimitServiceImpl(OpenApiSettingService settingService,
                                   RedisOpenApiRateLimiter redisLimiter,
                                   InMemoryOpenApiRateLimiter memoryLimiter,
                                   @Value("${app.open.rate-limit.mode:auto}") String mode) {
        this.settingService = settingService;
        this.redisLimiter = redisLimiter;
        this.memoryLimiter = memoryLimiter;
        this.memoryOnly = "memory".equalsIgnoreCase(mode == null ? "" : mode.trim());
    }

    @Override
    public RateLimitDecision acquire(SysOpenApp app) {
        OpenApiSettingService.OpenApiSettings settings = settingService.current();
        int limit = app.getRateLimitQps() == null ? settings.rateLimitDefault() : app.getRateLimitQps();
        int windowSeconds = settings.rateLimitWindowSeconds();
        long now = System.currentTimeMillis();
        int windowIndex = (int) (now / 1000 / windowSeconds);
        String key = "open:rate:" + app.getAppKey() + ":" + windowIndex;

        long used;
        boolean degraded;
        if (!memoryOnly && now >= redisDownUntil) {
            try {
                used = redisLimiter.increment(key, windowSeconds);
                degraded = false;
            } catch (Exception e) {
                redisDownUntil = now + REDIS_COOLDOWN_MS;
                log.warn("开放接口限流降级为进程内计数：appKey={}，原因={}", app.getAppKey(), e.getMessage());
                used = memoryLimiter.increment(key, windowSeconds);
                degraded = true;
            }
        } else {
            used = memoryLimiter.increment(key, windowSeconds);
            degraded = true;
        }

        long remainSeconds = windowSeconds - (now / 1000 % windowSeconds);
        return new RateLimitDecision(used <= limit, limit, windowSeconds, Math.max(remainSeconds, 1), degraded);
    }

}
