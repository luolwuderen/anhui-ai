package cn.com.css.biz.schedule;

import org.springframework.scheduling.support.CronExpression;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.Map;

/**
 * 任务定时触发判定：把任务配置（页面「执行方式=定时执行」下的频率、时间、周/月执行日、cron）
 * 换算为「当前时刻是否应当触发一次」。
 *
 * <p>口径：
 * <ul>
 *   <li>按「时间点槽位」判定：每日取当天的时间点，每周/每月额外校验执行日；</li>
 *   <li>槽位已过且本轮未执行（上次执行早于槽位）即触发，用于服务重启后的顺延补跑；</li>
 *   <li>错过策略为「跳过本次」时仅在槽位所在的一分钟内触发，不做补跑；</li>
 *   <li>自定义 cron 以「上次执行之后、当前时刻之前」的最近一次触发时间为槽位。</li>
 * </ul>
 */
public final class TaskScheduleCalculator {

    private static final LocalTime DEFAULT_TIME = LocalTime.of(2, 0);
    private static final int MAX_CRON_STEPS = 3000;

    private TaskScheduleCalculator() {
    }

    /**
     * @param config    任务配置（解析后的 configJson）
     * @param now       当前时刻
     * @param lastStart 该任务上一轮执行开始时间，从未执行为 null
     */
    public static boolean isDue(Map<String, Object> config, LocalDateTime now, LocalDateTime lastStart) {
        if (config == null || now == null) {
            return false;
        }
        LocalDate today = now.toLocalDate();
        LocalDate start = parseDate(config.get("start"));
        LocalDate end = parseDate(config.get("end"));
        if (start != null && today.isBefore(start)) {
            return false;
        }
        if (end != null && today.isAfter(end)) {
            return false;
        }

        String freq = text(config.get("freq"), "DAILY").toUpperCase();
        LocalDateTime slot;
        switch (freq) {
            case "CRON" -> slot = cronSlot(text(config.get("cron"), null), now, lastStart);
            case "WEEKLY" -> {
                if (!weekdayMatches(text(config.get("week"), null), today.getDayOfWeek())) {
                    return false;
                }
                slot = LocalDateTime.of(today, parseTime(config.get("time")));
            }
            case "MONTHLY" -> {
                Integer day = monthDay(text(config.get("day"), null));
                if (day == null || today.getDayOfMonth() != day) {
                    return false;
                }
                slot = LocalDateTime.of(today, parseTime(config.get("time")));
            }
            default -> slot = LocalDateTime.of(today, parseTime(config.get("time")));
        }
        if (slot == null || now.isBefore(slot)) {
            return false;
        }
        if (lastStart != null && !lastStart.isBefore(slot)) {
            return false;
        }
        String miss = text(config.get("miss"), "DEFER").toUpperCase();
        return !"SKIP".equals(miss) || now.isBefore(slot.plusMinutes(1));
    }

    private static LocalDateTime cronSlot(String cron, LocalDateTime now, LocalDateTime lastStart) {
        if (cron == null || cron.isBlank()) {
            return null;
        }
        CronExpression expression;
        try {
            expression = CronExpression.parse(cron.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
        // 有上次执行时间从其后一天算起，避免回溯过多；首次执行按最近一天回溯
        LocalDateTime from = lastStart != null && lastStart.isAfter(now.minusDays(1))
                ? lastStart.minusSeconds(1) : now.minusDays(1);
        LocalDateTime slot = null;
        LocalDateTime cursor = from;
        for (int i = 0; i < MAX_CRON_STEPS; i++) {
            LocalDateTime next = expression.next(cursor);
            if (next == null || next.isAfter(now)) {
                break;
            }
            slot = next;
            cursor = next.plusSeconds(1);
        }
        return slot;
    }

    private static boolean weekdayMatches(String week, DayOfWeek dayOfWeek) {
        if (week == null || week.isBlank()) {
            return true;
        }
        DayOfWeek target = switch (week.trim().toUpperCase()) {
            case "MON" -> DayOfWeek.MONDAY;
            case "TUE" -> DayOfWeek.TUESDAY;
            case "WED" -> DayOfWeek.WEDNESDAY;
            case "THU" -> DayOfWeek.THURSDAY;
            case "FRI" -> DayOfWeek.FRIDAY;
            case "SAT" -> DayOfWeek.SATURDAY;
            case "SUN" -> DayOfWeek.SUNDAY;
            default -> null;
        };
        return target == null || target == dayOfWeek;
    }

    private static Integer monthDay(String day) {
        if (day == null || day.isBlank()) {
            return null;
        }
        String digits = day.trim().toUpperCase().replace("DAY", "");
        try {
            int value = Integer.parseInt(digits);
            return value >= 1 && value <= 31 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static LocalTime parseTime(Object value) {
        String text = text(value, null);
        if (text == null) {
            return DEFAULT_TIME;
        }
        String normalized = text.trim();
        if (normalized.length() == 4) {
            normalized = "0" + normalized;
        }
        try {
            return LocalTime.parse(normalized);
        } catch (DateTimeParseException e) {
            return DEFAULT_TIME;
        }
    }

    private static LocalDate parseDate(Object value) {
        String text = text(value, null);
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String text(Object value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? fallback : text;
    }
}
