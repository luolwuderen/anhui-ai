package cn.com.css.biz.ai;

import cn.com.css.biz.ai.exception.AiModelException;
import cn.com.css.biz.config.AiQuotaProperties;
import cn.com.css.biz.dto.AiUsageSummaryVO.Quota;
import cn.com.css.biz.service.AiUsageService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 配额预算器（T06-18）：
 * 调用前核对日/月剩余配额并按压力自动降速；配额耗尽直接拒绝，由业务侧降到第 4 级纯规则；
 * 429 后进入冷却期，冷却结束自动回到主模型（235B）重试，形成可追溯的降级链。
 */
@Component
@RequiredArgsConstructor
public class AiQuotaGuard {

    private static final Logger log = LoggerFactory.getLogger(AiQuotaGuard.class);
    private static final long CACHE_MILLIS = 30_000L;

    private final AiQuotaProperties properties;
    private final AiUsageService usageService;

    private volatile Quota cachedQuota;
    private volatile long cachedAt;
    private volatile long cooldownUntil;

    /** 每次模型调用前执行：配额耗尽/冷却中直接抛错，压力超阈值时自动降速 */
    public void acquire() {
        if (!properties.isGuardEnabled()) {
            return;
        }
        Quota quota;
        try {
            quota = currentQuota();
        } catch (Exception e) {
            // 配额快照读取失败不阻断模型调用，避免守卫本身造成审核中断
            log.warn("配额快照读取失败，本次跳过配额守卫：{}", e.getMessage());
            return;
        }
        if (exceeded(quota.getDailyLimit(), quota.getDailyUsed())) {
            throw new AiModelException(AiModelException.QUOTA_EXHAUSTED,
                    "模型日配额已耗尽，剩余可跑项目 0，转纯规则兜底", false, null);
        }
        if (exceeded(quota.getMonthlyLimit(), quota.getMonthlyUsed())) {
            throw new AiModelException(AiModelException.QUOTA_EXHAUSTED,
                    "模型月配额已耗尽，剩余可跑项目 0，转纯规则兜底", false, null);
        }
        long now = System.currentTimeMillis();
        if (now < cooldownUntil) {
            int remain = (int) Math.ceil((cooldownUntil - now) / 1000.0);
            throw new AiModelException(AiModelException.RATE_LIMITED,
                    "模型通道 429 冷却中（剩余 " + remain + " 秒），按剩余配额降速", true, remain);
        }
        double pressure = Math.max(ratio(quota.getDailyLimit(), quota.getDailyUsed()),
                ratio(quota.getMonthlyLimit(), quota.getMonthlyUsed()));
        if (pressure >= properties.getThrottleThreshold()) {
            throttle();
        }
    }

    /** 429 后登记冷却窗口，冷却结束自动回切主模型 */
    public void onRateLimited(Integer retryAfterSeconds) {
        int seconds = retryAfterSeconds != null && retryAfterSeconds > 0
                ? Math.min(retryAfterSeconds, 300)
                : Math.max(1, properties.getCooldownSeconds());
        cooldownUntil = System.currentTimeMillis() + seconds * 1000L;
        log.warn("模型通道 429，进入 {} 秒冷却，剩余可跑项目 {} 个", seconds, cachedQuota == null ? -1
                : cachedQuota.getRemainingProjects());
    }

    /** 缓存 30 秒的配额快照，避免每次调用都做全表汇总 */
    private Quota currentQuota() {
        Quota cached = cachedQuota;
        long now = System.currentTimeMillis();
        if (cached != null && now - cachedAt < CACHE_MILLIS) {
            return cached;
        }
        synchronized (this) {
            if (cachedQuota != null && System.currentTimeMillis() - cachedAt < CACHE_MILLIS) {
                return cachedQuota;
            }
            cachedQuota = usageService.quota();
            cachedAt = System.currentTimeMillis();
            return cachedQuota;
        }
    }

    private void throttle() {
        int rpm = properties.getRpm();
        long interval = rpm > 0 ? 60_000L / rpm : 0L;
        long millis = Math.min(2_000L, Math.max(100L, interval));
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private boolean exceeded(long limit, long used) {
        return limit > 0 && used >= limit;
    }

    private double ratio(long limit, long used) {
        return limit <= 0 ? 0 : (double) used / limit;
    }
}
