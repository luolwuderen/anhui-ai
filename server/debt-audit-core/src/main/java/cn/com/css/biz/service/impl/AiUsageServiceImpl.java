package cn.com.css.biz.service.impl;

import cn.com.css.biz.config.AiQuotaProperties;
import cn.com.css.biz.dto.AiUsageSummaryVO.DimensionUsage;
import cn.com.css.biz.dto.AiUsageSummaryVO.PeriodUsage;
import cn.com.css.biz.dto.AiUsageSummaryVO.ProjectUsage;
import cn.com.css.biz.dto.AiUsageSummaryVO.Quota;
import cn.com.css.biz.dto.AiUsageSummaryVO.TrendPoint;
import cn.com.css.biz.dto.AiUsageSummaryVO;
import cn.com.css.biz.mapper.BizAiUsageMapper;
import cn.com.css.biz.service.AiUsageService;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link AiUsageService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class AiUsageServiceImpl implements AiUsageService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final BizAiUsageMapper usageMapper;
    private final SysDictItemMapper dictItemMapper;
    private final AiQuotaProperties quotaProperties;

    @Override
    public AiUsageSummaryVO summary(int days) {
        AiUsageSummaryVO vo = new AiUsageSummaryVO();
        vo.setToday(period(startOfToday()));
        vo.setMonth(period(startOfMonth()));
        vo.setTotal(period(null));
        vo.setQuota(quota());
        vo.setScenes(usageMapper.selectByScene(startOfMonth()));
        vo.setModels(usageMapper.selectByModel(startOfMonth()));
        vo.setProjects(usageMapper.selectByProject(startOfMonth()));
        vo.setTrend(trend(days));
        vo.setGeneratedAt(LocalDateTime.now().format(DATE_TIME));
        return vo;
    }

    @Override
    public PeriodUsage period(LocalDateTime since) {
        PeriodUsage usage = usageMapper.selectPeriod(since);
        if (usage == null) {
            usage = new PeriodUsage();
        }
        usage.setSuccessRate(usage.getCalls() <= 0 ? 0
                : BigDecimal.valueOf(usage.getSuccessCalls() * 100.0 / usage.getCalls())
                .setScale(2, RoundingMode.HALF_UP).doubleValue());
        usage.setEstimatedCost(cost(usage.getTotalTokens()));
        return usage;
    }

    @Override
    public long usedTodayTokens() {
        return period(startOfToday()).getTotalTokens();
    }

    @Override
    public long usedMonthTokens() {
        return period(startOfMonth()).getTotalTokens();
    }

    @Override
    public Quota quota() {
        long dailyUsed = usedTodayTokens();
        long monthlyUsed = usedMonthTokens();
        Quota quota = new Quota();
        quota.setDailyLimit(quotaProperties.getDailyTokens());
        quota.setDailyUsed(dailyUsed);
        quota.setDailyRemain(remain(quotaProperties.getDailyTokens(), dailyUsed));
        quota.setDailyPercent(percent(dailyUsed, quotaProperties.getDailyTokens()));
        quota.setMonthlyLimit(quotaProperties.getMonthlyTokens());
        quota.setMonthlyUsed(monthlyUsed);
        quota.setMonthlyRemain(remain(quotaProperties.getMonthlyTokens(), monthlyUsed));
        quota.setMonthlyPercent(percent(monthlyUsed, quotaProperties.getMonthlyTokens()));
        quota.setPerProjectTokens(quotaProperties.getPerProjectTokens());
        quota.setRemainingProjects(capacity(dailyUsed, monthlyUsed));
        quota.setMaxConcurrency(quotaProperties.getMaxConcurrency());
        quota.setTpm(quotaProperties.getTpm());
        quota.setRpm(quotaProperties.getRpm());
        quota.setCostPerMillionTokens(BigDecimal.valueOf(quotaProperties.getCostPerMillionTokens()));
        return quota;
    }

    @Override
    public long remainingProjects() {
        return capacity(usedTodayTokens(), usedMonthTokens());
    }

    private long capacity(long dailyUsed, long monthlyUsed) {
        long perProject = quotaProperties.getPerProjectTokens();
        if (perProject <= 0) {
            return 0;
        }
        long dailyRemain = remain(quotaProperties.getDailyTokens(), dailyUsed);
        long monthlyRemain = remain(quotaProperties.getMonthlyTokens(), monthlyUsed);
        return Math.min(dailyRemain, monthlyRemain) / perProject;
    }

    @Override
    public double pressure() {
        double daily = ratio(usedTodayTokens(), quotaProperties.getDailyTokens());
        double monthly = ratio(usedMonthTokens(), quotaProperties.getMonthlyTokens());
        return Math.max(daily, monthly);
    }

    @Override
    public byte[] exportCsv(int days) {
        LocalDateTime monthStart = startOfMonth();
        AiUsageSummaryVO summary = summary(days);

        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("模型用量看板导出时间,").append(summary.getGeneratedAt()).append('\n');
        csv.append("统计窗口,调用次数,成功次数,失败次数,降级次数,429次数,输入token,输出token,思考token,总token,平均耗时(ms),成功率(%),成本估算(元)\n");
        appendPeriod(csv, "今日", summary.getToday());
        appendPeriod(csv, "本月", summary.getMonth());
        appendPeriod(csv, "累计", summary.getTotal());

        csv.append('\n');
        csv.append("配额口径,数值\n");
        csv.append("日配额(token),").append(summary.getQuota().getDailyLimit()).append('\n');
        csv.append("日已用(token),").append(summary.getQuota().getDailyUsed()).append('\n');
        csv.append("日余量(token),").append(summary.getQuota().getDailyRemain()).append('\n');
        csv.append("月配额(token),").append(summary.getQuota().getMonthlyLimit()).append('\n');
        csv.append("月已用(token),").append(summary.getQuota().getMonthlyUsed()).append('\n');
        csv.append("月余量(token),").append(summary.getQuota().getMonthlyRemain()).append('\n');
        csv.append("单项目预计消耗(token),").append(summary.getQuota().getPerProjectTokens()).append('\n');
        csv.append("剩余可承载项目数,").append(summary.getQuota().getRemainingProjects()).append('\n');

        csv.append('\n');
        csv.append("场景分布（本月）,调用次数,总token,平均耗时(ms),降级次数,429次数\n");
        Map<String, String> sceneNames = dictNames("ai_scene");
        appendDimensions(csv, summary.getScenes(), sceneNames);

        csv.append('\n');
        csv.append("模型分布（本月）,调用次数,总token,平均耗时(ms),降级次数,429次数\n");
        appendDimensions(csv, summary.getModels(), Map.of());

        csv.append('\n');
        csv.append("项目分布（本月 TOP10）,调用次数,总token\n");
        for (ProjectUsage project : summary.getProjects()) {
            csv.append(cell(project.getProjectName())).append(',')
                    .append(project.getCalls()).append(',')
                    .append(project.getTotalTokens()).append('\n');
        }

        csv.append('\n');
        csv.append("日期,调用次数,总token,429次数\n");
        for (TrendPoint point : summary.getTrend()) {
            csv.append(point.getDate()).append(',')
                    .append(point.getCalls()).append(',')
                    .append(point.getTotalTokens()).append(',')
                    .append(point.getRateLimitedCalls()).append('\n');
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private List<TrendPoint> trend(int days) {
        int window = Math.min(Math.max(days, 1), 90);
        LocalDate from = LocalDate.now().minusDays(window - 1L);
        List<TrendPoint> rows = usageMapper.selectTrend(from.atStartOfDay());
        Map<String, TrendPoint> indexed = new HashMap<>();
        for (TrendPoint row : rows) {
            indexed.put(row.getDate(), row);
        }
        List<TrendPoint> result = new ArrayList<>();
        for (int i = 0; i < window; i++) {
            String date = from.plusDays(i).format(DATE);
            TrendPoint point = indexed.get(date);
            if (point == null) {
                point = new TrendPoint();
                point.setDate(date);
            }
            result.add(point);
        }
        return result;
    }

    private void appendPeriod(StringBuilder csv, String label, PeriodUsage usage) {
        csv.append(label).append(',')
                .append(usage.getCalls()).append(',')
                .append(usage.getSuccessCalls()).append(',')
                .append(usage.getFailedCalls()).append(',')
                .append(usage.getDegradedCalls()).append(',')
                .append(usage.getRateLimitedCalls()).append(',')
                .append(usage.getPromptTokens()).append(',')
                .append(usage.getCompletionTokens()).append(',')
                .append(usage.getReasoningTokens()).append(',')
                .append(usage.getTotalTokens()).append(',')
                .append(usage.getAvgLatencyMs()).append(',')
                .append(usage.getSuccessRate()).append(',')
                .append(usage.getEstimatedCost()).append('\n');
    }

    private void appendDimensions(StringBuilder csv, List<DimensionUsage> rows, Map<String, String> names) {
        for (DimensionUsage row : rows) {
            csv.append(cell(names.getOrDefault(row.getCode(), row.getCode()))).append(',')
                    .append(row.getCalls()).append(',')
                    .append(row.getTotalTokens()).append(',')
                    .append(row.getAvgLatencyMs()).append(',')
                    .append(row.getDegradedCalls()).append(',')
                    .append(row.getRateLimitedCalls()).append('\n');
        }
    }

    private Map<String, String> dictNames(String typeCode) {
        Map<String, String> names = new HashMap<>();
        List<SysDictItem> items = dictItemMapper.selectList(new LambdaQueryWrapper<SysDictItem>()
                .eq(SysDictItem::getTypeCode, typeCode));
        for (SysDictItem item : items) {
            names.put(item.getCode(), item.getName());
        }
        return names;
    }

    private BigDecimal cost(long tokens) {
        if (quotaProperties.getCostPerMillionTokens() <= 0 || tokens <= 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(tokens)
                .divide(BigDecimal.valueOf(1_000_000), 6, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(quotaProperties.getCostPerMillionTokens()))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private String cell(String value) {
        if (value == null) {
            return "";
        }
        String text = value.replace("\"", "\"\"");
        return text.contains(",") || text.contains("\n") ? "\"" + text + "\"" : text;
    }

    private LocalDateTime startOfToday() {
        return LocalDate.now().atStartOfDay();
    }

    private LocalDateTime startOfMonth() {
        return LocalDate.now().withDayOfMonth(1).atStartOfDay();
    }

    private long remain(long limit, long used) {
        return limit <= 0 ? Long.MAX_VALUE : Math.max(0, limit - used);
    }

    private double percent(long used, long limit) {
        if (limit <= 0) {
            return 0;
        }
        return BigDecimal.valueOf(Math.min(used, limit) * 100.0 / limit)
                .setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private double ratio(long used, long limit) {
        return limit <= 0 ? 0 : (double) used / limit;
    }
}
