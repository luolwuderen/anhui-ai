package cn.com.css.biz.service;

import cn.com.css.biz.config.AiQuotaProperties;
import cn.com.css.biz.dto.AiUsageSummaryVO.DimensionUsage;
import cn.com.css.biz.dto.AiUsageSummaryVO.PeriodUsage;
import cn.com.css.biz.dto.AiUsageSummaryVO.ProjectUsage;
import cn.com.css.biz.dto.AiUsageSummaryVO.TrendPoint;
import cn.com.css.biz.dto.AiUsageSummaryVO;
import cn.com.css.biz.mapper.BizAiUsageMapper;
import cn.com.css.biz.service.impl.AiUsageServiceImpl;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class AiUsageServiceTest {

    @Mock
    private BizAiUsageMapper usageMapper;
    @Mock
    private SysDictItemMapper dictItemMapper;

    private AiQuotaProperties quotaProperties;
    private AiUsageService service;

    @BeforeEach
    void setUp() {
        quotaProperties = new AiQuotaProperties();
        quotaProperties.setDailyTokens(100_000);
        quotaProperties.setMonthlyTokens(400_000);
        quotaProperties.setPerProjectTokens(1_000);
        quotaProperties.setMaxConcurrency(10);
        quotaProperties.setTpm(210_000);
        quotaProperties.setRpm(22);
        service = new AiUsageServiceImpl(usageMapper, dictItemMapper, quotaProperties);
    }

    @Test
    @DisplayName("看板汇总：日/月/累计、成功率、配额余量与可承载项目数")
    void summaryAggregatesQuotaAndCapacity() {
        PeriodUsage today = period(10, 9, 1_000, 120);
        PeriodUsage month = period(40, 38, 5_000, 150);
        PeriodUsage total = period(80, 76, 9_000, 160);
        when(usageMapper.selectPeriod(any())).thenReturn(today, month, total, today, month);
        when(usageMapper.selectByScene(any())).thenReturn(List.of(dimension("RULE", 20, 3_000)));
        when(usageMapper.selectByModel(any())).thenReturn(List.of(dimension("Qwen3-235B-A22B", 20, 3_000)));
        when(usageMapper.selectByProject(any())).thenReturn(List.of(project(7L, "城东产业园区", 12, 2_000)));
        when(usageMapper.selectTrend(any())).thenReturn(List.of(trend(LocalDate.now().toString(), 6, 800, 1)));

        AiUsageSummaryVO summary = service.summary(7);

        assertThat(summary.getToday().getTotalTokens()).isEqualTo(1_000);
        assertThat(summary.getToday().getSuccessRate()).isEqualTo(90.0);
        assertThat(summary.getMonth().getCalls()).isEqualTo(40);
        assertThat(summary.getTotal().getTotalTokens()).isEqualTo(9_000);
        assertThat(summary.getQuota().getDailyRemain()).isEqualTo(99_000);
        assertThat(summary.getQuota().getDailyPercent()).isEqualTo(1.0);
        assertThat(summary.getQuota().getMonthlyRemain()).isEqualTo(395_000);
        assertThat(summary.getQuota().getRemainingProjects()).isEqualTo(99);
        assertThat(summary.getScenes()).hasSize(1);
        assertThat(summary.getProjects().get(0).getProjectName()).isEqualTo("城东产业园区");
        assertThat(summary.getTrend()).hasSize(7);
        assertThat(summary.getTrend().get(6).getTotalTokens()).isEqualTo(800);
        assertThat(summary.getTrend().get(0).getTotalTokens()).isZero();
    }

    @Test
    @DisplayName("成本折算：配置单价后按 token 折算，未配置时为 0")
    void costUsesConfiguredUnitPrice() {
        when(usageMapper.selectPeriod(any())).thenReturn(period(10, 10, 1_000, 100));
        when(usageMapper.selectByScene(any())).thenReturn(List.of());
        when(usageMapper.selectByModel(any())).thenReturn(List.of());
        when(usageMapper.selectByProject(any())).thenReturn(List.of());
        when(usageMapper.selectTrend(any())).thenReturn(List.of());

        assertThat(service.summary(1).getToday().getEstimatedCost()).isEqualByComparingTo("0");

        quotaProperties.setCostPerMillionTokens(10.0);
        assertThat(service.summary(1).getToday().getEstimatedCost()).isEqualByComparingTo("0.01");
    }

    @Test
    @DisplayName("配额压力：超过日阈值返回大于等于 1 的压力值")
    void pressureReflectsUsageRatio() {
        quotaProperties.setDailyTokens(1_000);
        when(usageMapper.selectPeriod(any())).thenReturn(period(10, 10, 900, 100));

        assertThat(service.pressure()).isGreaterThanOrEqualTo(0.9);
    }

    @Test
    @DisplayName("导出 CSV：包含汇总、配额口径、场景分布与日趋势")
    void exportContainsSections() {
        when(usageMapper.selectPeriod(any())).thenReturn(period(10, 9, 1_000, 120));
        when(usageMapper.selectByScene(any())).thenReturn(List.of(dimension("RULE", 6, 600)));
        when(usageMapper.selectByModel(any())).thenReturn(List.of(dimension("Qwen3.5", 4, 400)));
        when(usageMapper.selectByProject(any())).thenReturn(List.of(project(null, "未关联项目", 5, 500)));
        when(usageMapper.selectTrend(any())).thenReturn(List.of(trend(LocalDate.now().minusDays(1).toString(), 5, 500, 2)));
        SysDictItem item = new SysDictItem();
        item.setTypeCode("ai_scene");
        item.setCode("RULE");
        item.setName("规则语义研判");
        when(dictItemMapper.selectList(any())).thenReturn(List.of(item));

        String csv = new String(service.exportCsv(3), StandardCharsets.UTF_8);

        assertThat(csv).contains("模型用量看板导出时间");
        assertThat(csv).contains("剩余可承载项目数");
        assertThat(csv).contains("规则语义研判");
        assertThat(csv).contains("日期,调用次数,总token,429次数");
        assertThat(csv).contains(LocalDate.now().minusDays(1) + ",5,500,2");
    }

    private PeriodUsage period(long calls, long success, long tokens, long latency) {
        PeriodUsage usage = new PeriodUsage();
        usage.setCalls(calls);
        usage.setSuccessCalls(success);
        usage.setFailedCalls(calls - success);
        usage.setTotalTokens(tokens);
        usage.setAvgLatencyMs(latency);
        return usage;
    }

    private DimensionUsage dimension(String code, long calls, long tokens) {
        DimensionUsage usage = new DimensionUsage();
        usage.setCode(code);
        usage.setCalls(calls);
        usage.setTotalTokens(tokens);
        return usage;
    }

    private ProjectUsage project(Long id, String name, long calls, long tokens) {
        ProjectUsage usage = new ProjectUsage();
        usage.setProjectId(id);
        usage.setProjectName(name);
        usage.setCalls(calls);
        usage.setTotalTokens(tokens);
        return usage;
    }

    private TrendPoint trend(String date, long calls, long tokens, long rateLimited) {
        TrendPoint point = new TrendPoint();
        point.setDate(date);
        point.setCalls(calls);
        point.setTotalTokens(tokens);
        point.setRateLimitedCalls(rateLimited);
        return point;
    }
}
