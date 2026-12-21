package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 模型用量与成本看板汇总（T09-16）。
 */
@Data
public class AiUsageSummaryVO {

    private PeriodUsage today;
    private PeriodUsage month;
    private PeriodUsage total;
    private Quota quota;
    private List<DimensionUsage> scenes = new ArrayList<>();
    private List<DimensionUsage> models = new ArrayList<>();
    private List<ProjectUsage> projects = new ArrayList<>();
    private List<TrendPoint> trend = new ArrayList<>();
    private String generatedAt;

    /** 统计窗口：日/月/累计 */
    @Data
    public static class PeriodUsage {
        private long calls;
        private long successCalls;
        private long failedCalls;
        private long degradedCalls;
        private long rateLimitedCalls;
        private long promptTokens;
        private long completionTokens;
        private long reasoningTokens;
        private long totalTokens;
        private long avgLatencyMs;
        private double successRate;
        /** 按配置单价折算的成本（元），未配置单价时为 0 */
        private BigDecimal estimatedCost = BigDecimal.ZERO;
    }

    /** 按场景/模型分布 */
    @Data
    public static class DimensionUsage {
        private String code;
        private long calls;
        private long totalTokens;
        private long avgLatencyMs;
        private long degradedCalls;
        private long rateLimitedCalls;
    }

    /** 按项目分布 */
    @Data
    public static class ProjectUsage {
        private Long projectId;
        private String projectName;
        private long calls;
        private long totalTokens;
    }

    /** 按日趋势 */
    @Data
    public static class TrendPoint {
        private String date;
        private long calls;
        private long totalTokens;
        private long rateLimitedCalls;
    }

    /** 配额余量与可承载项目数 */
    @Data
    public static class Quota {
        private long dailyLimit;
        private long dailyUsed;
        private long dailyRemain;
        private double dailyPercent;
        private long monthlyLimit;
        private long monthlyUsed;
        private long monthlyRemain;
        private double monthlyPercent;
        private long perProjectTokens;
        private long remainingProjects;
        private int maxConcurrency;
        private int tpm;
        private int rpm;
        private BigDecimal costPerMillionTokens;
    }
}
