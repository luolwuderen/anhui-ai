package cn.com.css.biz.service;

import cn.com.css.biz.dto.AiUsageSummaryVO.PeriodUsage;
import cn.com.css.biz.dto.AiUsageSummaryVO.Quota;
import cn.com.css.biz.dto.AiUsageSummaryVO;

import java.time.LocalDateTime;

/**
 * 模型用量看板（T09-16）：日/月/累计 token、场景/模型/项目分布、配额余量、429 趋势与导出。
 */
public interface AiUsageService {

    AiUsageSummaryVO summary(int days);

    PeriodUsage period(LocalDateTime since);

    /** 今日已用 token（配额守卫与看板共用） */
    long usedTodayTokens();

    /** 本月已用 token */
    long usedMonthTokens();

    Quota quota();

    /** 按日/月剩余配额反推还可承载的项目数 */
    long remainingProjects();

    /**
     * 配额紧张程度：0 表示余量充足，≥1 表示已超阈值（自动降速），≥2 表示配额耗尽。
     * 供降级链与配额预算器判定（T06-18）。
     */
    double pressure();

    byte[] exportCsv(int days);
}
