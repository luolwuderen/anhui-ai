package cn.com.css.biz.schedule;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TaskScheduleCalculatorTest {

    @Test
    @DisplayName("每日任务到达执行时间点后首次触发，之后同一天不再重复")
    void shouldTriggerDailyOnceAfterSlot() {
        Map<String, Object> config = config("DAILY", "02:00");
        LocalDateTime slot = LocalDateTime.of(2026, 12, 17, 2, 0);

        assertThat(TaskScheduleCalculator.isDue(config, slot.minusMinutes(1), null)).isFalse();
        assertThat(TaskScheduleCalculator.isDue(config, slot.plusSeconds(5), null)).isTrue();
        assertThat(TaskScheduleCalculator.isDue(config, slot.plusMinutes(30), slot.plusSeconds(1))).isFalse();
        // 上一次执行在昨天，今天的槽位仍应补跑
        assertThat(TaskScheduleCalculator.isDue(config, slot.plusMinutes(30), slot.minusDays(1))).isTrue();
    }

    @Test
    @DisplayName("每周任务仅在指定执行日触发")
    void shouldTriggerWeeklyOnlyOnConfiguredWeekday() {
        Map<String, Object> config = config("WEEKLY", "02:00");
        config.put("week", "MON");
        LocalDateTime monday = LocalDateTime.of(2026, 12, 21, 2, 0);
        LocalDateTime tuesday = LocalDateTime.of(2026, 12, 22, 2, 0);

        assertThat(TaskScheduleCalculator.isDue(config, monday, null)).isTrue();
        assertThat(TaskScheduleCalculator.isDue(config, tuesday, null)).isFalse();
    }

    @Test
    @DisplayName("每月任务仅在指定执行日触发")
    void shouldTriggerMonthlyOnlyOnConfiguredDay() {
        Map<String, Object> config = config("MONTHLY", "02:00");
        config.put("day", "DAY15");

        assertThat(TaskScheduleCalculator.isDue(config, LocalDateTime.of(2026, 12, 15, 2, 0), null)).isTrue();
        assertThat(TaskScheduleCalculator.isDue(config, LocalDateTime.of(2026, 12, 16, 2, 0), null)).isFalse();
    }

    @Test
    @DisplayName("自定义 cron 取上次执行之后最近一次触发时间为槽位")
    void shouldUseCronSlotAfterLastRun() {
        Map<String, Object> config = config("CRON", "02:00");
        config.put("cron", "0 0 3 * * ?");
        LocalDateTime now = LocalDateTime.of(2026, 12, 17, 3, 0, 10);

        // 今天 03:00 已触发且从未执行过，应补跑一次
        assertThat(TaskScheduleCalculator.isDue(config, now, null)).isTrue();
        // 上次执行已在槽位之后，不再重复
        assertThat(TaskScheduleCalculator.isDue(config, now, LocalDateTime.of(2026, 12, 17, 3, 0, 1))).isFalse();
        assertThat(TaskScheduleCalculator.isDue(config, LocalDateTime.of(2026, 12, 17, 2, 59, 59),
                LocalDateTime.of(2026, 12, 17, 2, 59, 59))).isFalse();
    }

    @Test
    @DisplayName("错过策略为跳过本次时只在槽位当分钟内触发")
    void shouldSkipMissedSlotWhenPolicySkip() {
        Map<String, Object> config = config("DAILY", "02:00");
        config.put("miss", "SKIP");
        LocalDateTime slot = LocalDateTime.of(2026, 12, 17, 2, 0);

        assertThat(TaskScheduleCalculator.isDue(config, slot.plusSeconds(20), null)).isTrue();
        assertThat(TaskScheduleCalculator.isDue(config, slot.plusMinutes(10), null)).isFalse();
    }

    @Test
    @DisplayName("生效与结束日期之外不触发")
    void shouldRespectEffectiveDateRange() {
        Map<String, Object> config = config("DAILY", "02:00");
        config.put("start", "2027-01-01");
        config.put("end", "2027-01-31");

        assertThat(TaskScheduleCalculator.isDue(config, LocalDateTime.of(2026, 12, 17, 2, 0), null)).isFalse();
        assertThat(TaskScheduleCalculator.isDue(config, LocalDateTime.of(2027, 1, 10, 2, 0), null)).isTrue();
        assertThat(TaskScheduleCalculator.isDue(config, LocalDateTime.of(2027, 2, 1, 2, 0), null)).isFalse();
    }

    @Test
    @DisplayName("配置缺失时按默认每日 02:00 判定，非法 cron 不触发")
    void shouldFallbackToDefaultDailyTime() {
        assertThat(TaskScheduleCalculator.isDue(Map.of(), LocalDateTime.of(2026, 12, 17, 1, 0), null)).isFalse();
        assertThat(TaskScheduleCalculator.isDue(Map.of(), LocalDateTime.of(2026, 12, 17, 2, 30), null)).isTrue();

        Map<String, Object> broken = config("CRON", "02:00");
        broken.put("cron", "not-a-cron");
        assertThat(TaskScheduleCalculator.isDue(broken, LocalDateTime.of(2026, 12, 17, 3, 0), null)).isFalse();
    }

    private Map<String, Object> config(String freq, String time) {
        Map<String, Object> config = new HashMap<>();
        config.put("freq", freq);
        config.put("time", time);
        config.put("miss", "DEFER");
        return config;
    }
}
