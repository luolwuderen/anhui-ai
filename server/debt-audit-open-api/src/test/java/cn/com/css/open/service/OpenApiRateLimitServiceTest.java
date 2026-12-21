package cn.com.css.open.service;

import cn.com.css.open.entity.SysOpenApp;
import cn.com.css.open.limiter.InMemoryOpenApiRateLimiter;
import cn.com.css.open.limiter.RedisOpenApiRateLimiter;
import cn.com.css.open.service.impl.OpenApiRateLimitServiceImpl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpenApiRateLimitServiceTest {

    @Mock
    private OpenApiSettingService settingService;
    @Mock
    private RedisOpenApiRateLimiter redisLimiter;
    @Mock
    private InMemoryOpenApiRateLimiter memoryLimiter;

    private SysOpenApp app;

    @BeforeEach
    void setUp() {
        app = new SysOpenApp();
        app.setAppKey("aklimit");
        app.setRateLimitQps(2);
        when(settingService.current())
                .thenReturn(new OpenApiSettingService.OpenApiSettings(30, 60, 10, 30));
    }

    @Test
    @DisplayName("Redis 正常时按应用额度判定，未超限放行且不降级")
    void shouldAllowWithinRedisQuota() {
        when(redisLimiter.increment(anyString(), anyInt())).thenReturn(1L);
        OpenApiRateLimitService service = new OpenApiRateLimitServiceImpl(
                settingService, redisLimiter, memoryLimiter, "auto");

        OpenApiRateLimitService.RateLimitDecision decision = service.acquire(app);

        assertThat(decision.allowed()).isTrue();
        assertThat(decision.degraded()).isFalse();
        assertThat(decision.limit()).isEqualTo(2);
        assertThat(decision.retryAfterSeconds()).isBetween(1L, 10L);
        verify(memoryLimiter, never()).increment(anyString(), anyInt());
    }

    @Test
    @DisplayName("超过额度返回不放行，并给出重试等待秒数")
    void shouldRejectOverQuota() {
        when(redisLimiter.increment(anyString(), anyInt())).thenReturn(3L);
        OpenApiRateLimitService service = new OpenApiRateLimitServiceImpl(
                settingService, redisLimiter, memoryLimiter, "auto");

        OpenApiRateLimitService.RateLimitDecision decision = service.acquire(app);

        assertThat(decision.allowed()).isFalse();
        assertThat(decision.retryAfterSeconds()).isBetween(1L, 10L);
    }

    @Test
    @DisplayName("Redis 异常时降级为进程内计数，冷却期内不再重试 Redis")
    void shouldFallbackToMemoryWhenRedisFails() {
        when(redisLimiter.increment(anyString(), anyInt()))
                .thenThrow(new IllegalStateException("连接被拒绝"));
        when(memoryLimiter.increment(anyString(), anyInt())).thenReturn(1L, 2L);
        OpenApiRateLimitService service = new OpenApiRateLimitServiceImpl(
                settingService, redisLimiter, memoryLimiter, "auto");

        OpenApiRateLimitService.RateLimitDecision first = service.acquire(app);
        OpenApiRateLimitService.RateLimitDecision second = service.acquire(app);

        assertThat(first.degraded()).isTrue();
        assertThat(second.degraded()).isTrue();
        assertThat(second.allowed()).isTrue();
        // 冷却期内只尝试一次 Redis，避免每次请求都等待连接超时
        verify(redisLimiter, times(1)).increment(anyString(), anyInt());
        verify(memoryLimiter, times(2)).increment(anyString(), anyInt());
    }

    @Test
    @DisplayName("显式配置 memory 模式时直接使用进程内限流")
    void shouldUseMemoryOnlyMode() {
        when(memoryLimiter.increment(anyString(), anyInt())).thenReturn(1L);
        OpenApiRateLimitService service = new OpenApiRateLimitServiceImpl(
                settingService, redisLimiter, memoryLimiter, "memory");

        OpenApiRateLimitService.RateLimitDecision decision = service.acquire(app);

        assertThat(decision.degraded()).isTrue();
        verify(redisLimiter, never()).increment(anyString(), anyInt());
    }
}
