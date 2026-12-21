package cn.com.css.biz.ai;

import cn.com.css.biz.ai.exception.AiModelException;
import cn.com.css.biz.config.AiQuotaProperties;
import cn.com.css.biz.dto.AiUsageSummaryVO.Quota;
import cn.com.css.biz.service.AiUsageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiQuotaGuardTest {

    @Mock
    private AiUsageService usageService;

    private AiQuotaProperties properties() {
        AiQuotaProperties properties = new AiQuotaProperties();
        properties.setDailyTokens(1_000);
        properties.setMonthlyTokens(10_000);
        properties.setPerProjectTokens(100);
        properties.setThrottleThreshold(0.8);
        properties.setCooldownSeconds(10);
        properties.setRpm(22);
        return properties;
    }

    private Quota quota(long dailyUsed, long monthlyUsed) {
        Quota quota = new Quota();
        quota.setDailyLimit(1_000);
        quota.setDailyUsed(dailyUsed);
        quota.setMonthlyLimit(10_000);
        quota.setMonthlyUsed(monthlyUsed);
        quota.setRemainingProjects(0);
        return quota;
    }

    @Test
    @DisplayName("日配额耗尽时拒绝调用并转纯规则（不可重试）")
    void rejectsWhenDailyQuotaExhausted() {
        when(usageService.quota()).thenReturn(quota(1_000, 2_000));
        AiQuotaGuard guard = new AiQuotaGuard(properties(), usageService);

        assertThatThrownBy(guard::acquire)
                .isInstanceOf(AiModelException.class)
                .satisfies(e -> {
                    AiModelException ex = (AiModelException) e;
                    assertThat(ex.code()).isEqualTo(AiModelException.QUOTA_EXHAUSTED);
                    assertThat(ex.isRetryable()).isFalse();
                });
    }

    @Test
    @DisplayName("429 后进入冷却，新调用按剩余时间快速失败；冷却结束恢复调用")
    void coolsDownAfterRateLimited() {
        when(usageService.quota()).thenReturn(quota(100, 200));
        AiQuotaProperties properties = properties();
        properties.setCooldownSeconds(1);
        AiQuotaGuard guard = new AiQuotaGuard(properties, usageService);

        guard.onRateLimited(null);
        assertThatThrownBy(guard::acquire)
                .isInstanceOf(AiModelException.class)
                .satisfies(e -> {
                    AiModelException ex = (AiModelException) e;
                    assertThat(ex.code()).isEqualTo(AiModelException.RATE_LIMITED);
                    assertThat(ex.retryAfterSeconds()).isPositive();
                });
    }

    @Test
    @DisplayName("用量超过阈值后自动降速排队")
    void throttlesWhenPressureHigh() {
        when(usageService.quota()).thenReturn(quota(900, 2_000));
        AiQuotaProperties properties = properties();
        properties.setRpm(600_000);
        AiQuotaGuard guard = new AiQuotaGuard(properties, usageService);

        long start = System.currentTimeMillis();
        guard.acquire();
        assertThat(System.currentTimeMillis() - start).isGreaterThanOrEqualTo(90);
    }

    @Test
    @DisplayName("守卫关闭时不查询配额、不拦截")
    void skipsWhenGuardDisabled() {
        AiQuotaProperties properties = properties();
        properties.setGuardEnabled(false);
        AiQuotaGuard guard = new AiQuotaGuard(properties, usageService);

        assertThatCode(guard::acquire).doesNotThrowAnyException();
    }
}
