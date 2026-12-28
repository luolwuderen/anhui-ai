package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizProjectArchive;
import cn.com.css.biz.entity.BizProjectBudget;
import cn.com.css.biz.entity.BizProjectRevenueDetail;
import cn.com.css.biz.entity.BizRevenueBenchmark;
import cn.com.css.biz.mapper.BizProjectArchiveMapper;
import cn.com.css.biz.mapper.BizProjectBudgetMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizProjectRevenueDetailMapper;
import cn.com.css.biz.mapper.BizRevenueBenchmarkMapper;
import cn.com.css.system.mapper.SysParamMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewEvidenceResolverTest {

    @Mock private BizProjectBudgetMapper budgetMapper;
    @Mock private BizProjectArchiveMapper archiveMapper;
    @Mock private BizProjectRevenueDetailMapper revenueDetailMapper;
    @Mock private BizRevenueBenchmarkMapper benchmarkMapper;
    @Mock private BizProjectMapper projectMapper;
    @Mock private SysParamMapper paramMapper;

    @BeforeEach
    void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, BizProjectBudget.class);
        TableInfoHelper.initTableInfo(assistant, BizProjectRevenueDetail.class);
        TableInfoHelper.initTableInfo(assistant, BizRevenueBenchmark.class);
        org.mockito.Mockito.lenient().when(paramMapper.selectParams(any())).thenReturn(List.of());
    }

    @Test
    @DisplayName("预算明细完整且覆盖倍数达标时输出 BUD_OK=1")
    void budgetEvidencePasses() {
        BizProjectBudget row = new BizProjectBudget();
        row.setBudgetYear("2026");
        row.setOperatingIncome(new BigDecimal("12000"));
        row.setOperatingCost(new BigDecimal("4000"));
        row.setBondFinancingAmount(new BigDecimal("5000"));
        row.setBondRepayAmount(new BigDecimal("5000"));
        row.setMarketFinancingAmount(new BigDecimal("1000"));
        row.setMarketRepayAmount(new BigDecimal("1000"));
        row.setBondInterestAmount(BigDecimal.ZERO);
        row.setCumulativeBalance(new BigDecimal("2000"));
        row.setCoverageRatio(new BigDecimal("1.35"));
        when(budgetMapper.selectList(any())).thenReturn(List.of(row));

        BizProjectArchive archive = new BizProjectArchive();
        archive.setInvestAmount(new BigDecimal("6000"));
        when(archiveMapper.selectById(15L)).thenReturn(archive);

        BudgetEvidenceResolver resolver = new BudgetEvidenceResolver(
                budgetMapper, archiveMapper, paramMapper);

        Map<String, Object> vars = resolver.resolve(15L);

        assertThat(vars).containsEntry("BUD_READY@BUD", 1)
                .containsEntry("BUD_OK@BUD", 1)
                .containsEntry("BUD_BOND_BALANCE_OK@BUD", 1)
                .containsEntry("BUD_MARKET_BALANCE_OK@BUD", 1)
                .containsEntry("BUD_CASH_BALANCE_OK@BUD", 1);
        assertThat(vars.get("BUD_DETAIL@BUD").toString()).contains("2026年");
    }

    @Test
    @DisplayName("没有预算明细时不下发 BUD_READY")
    void budgetEvidenceMissing() {
        when(budgetMapper.selectList(any())).thenReturn(List.of());
        BudgetEvidenceResolver resolver = new BudgetEvidenceResolver(
                budgetMapper, archiveMapper, paramMapper);

        assertThat(resolver.resolve(15L)).doesNotContainKey("BUD_READY@BUD");
    }

    @Test
    @DisplayName("教育收入：元单价按学年月份计算并换算万元，通过基准与公式校验")
    void tuitionRevenuePasses() {
        BizProjectRevenueDetail detail = new BizProjectRevenueDetail();
        detail.setIncomeType("TUITION");
        detail.setIncomeYear("2026");
        detail.setPriceUnit("元/人·年");
        detail.setUnitPrice(new BigDecimal("5000"));
        detail.setQuantity(new BigDecimal("1000"));
        detail.setServiceMonths(10);
        detail.setAnnualIncome(new BigDecimal("500"));
        detail.setPricingBasisType("OFFICIAL_PRICE");
        detail.setAuthoritativeRef(1);
        detail.setCalcNote("按1000人、10个月学年口径测算，单价为学年总价");
        when(revenueDetailMapper.selectList(any())).thenReturn(List.of(detail));

        BizRevenueBenchmark benchmark = new BizRevenueBenchmark();
        benchmark.setIncomeType("TUITION");
        benchmark.setStatus("ENABLED");
        benchmark.setPriceUpperLimit(new BigDecimal("6000"));
        benchmark.setMonthsMax(new BigDecimal("10"));
        when(benchmarkMapper.selectList(any())).thenReturn(List.of(benchmark));

        RevenueEvidenceResolver resolver = new RevenueEvidenceResolver(
                revenueDetailMapper, benchmarkMapper, projectMapper, paramMapper);

        Map<String, Object> vars = resolver.resolve(15L);

        assertThat(vars).containsEntry("REV09_PRESENT@REV", 1)
                .containsEntry("REV09_OK@REV", 1);
        assertThat(vars.get("REV_DETAIL_09@REV").toString()).contains("公式测算值 500");
    }

    @Test
    @DisplayName("仅引用可研且无权威来源属于依据无效，输出 FAIL 而不是依据不足")
    void feasibilityOnlyWithoutAuthoritativeRefFails() {
        BizProjectRevenueDetail detail = new BizProjectRevenueDetail();
        detail.setIncomeType("TUITION");
        detail.setAnnualIncome(new BigDecimal("500"));
        detail.setPricingBasisType("FEASIBILITY_ONLY");
        detail.setAuthoritativeRef(0);
        when(revenueDetailMapper.selectList(any())).thenReturn(List.of(detail));
        when(benchmarkMapper.selectList(any())).thenReturn(List.of());

        RevenueEvidenceResolver resolver = new RevenueEvidenceResolver(
                revenueDetailMapper, benchmarkMapper, projectMapper, paramMapper);

        Map<String, Object> vars = resolver.resolve(15L);

        assertThat(vars).containsEntry("REV09_PRESENT@REV", 1)
                .containsEntry("REV09_OK@REV", 0);
    }

    @Test
    @DisplayName("历史比较类收入缺历史数据时依据不足，不误判为不通过")
    void missingHistoryIncomeIsInsufficient() {
        BizProjectRevenueDetail detail = new BizProjectRevenueDetail();
        detail.setIncomeType("SERVICE_AREA");
        detail.setAnnualIncome(new BigDecimal("300"));
        detail.setPricingBasisType("HISTORY");
        detail.setAuthoritativeRef(1);
        when(revenueDetailMapper.selectList(any())).thenReturn(List.of(detail));

        BizRevenueBenchmark benchmark = new BizRevenueBenchmark();
        benchmark.setIncomeType("SERVICE_AREA");
        benchmark.setStatus("ENABLED");
        benchmark.setIncomeUpperLimit(new BigDecimal("400"));
        when(benchmarkMapper.selectList(any())).thenReturn(List.of(benchmark));

        RevenueEvidenceResolver resolver = new RevenueEvidenceResolver(
                revenueDetailMapper, benchmarkMapper, projectMapper, paramMapper);

        Map<String, Object> vars = resolver.resolve(15L);

        assertThat(vars).containsEntry("REV02_PRESENT@REV", 1)
                .doesNotContainKey("REV02_OK@REV");
    }

    @Test
    @DisplayName("预算字段缺失时只给 READY 和分项状态，不输出 BUD_OK=0")
    void budgetMissingFieldsAreInsufficientNotFailed() {
        BizProjectBudget row = new BizProjectBudget();
        row.setBudgetYear("2026");
        when(budgetMapper.selectList(any())).thenReturn(List.of(row));
        BizProjectArchive archive = new BizProjectArchive();
        archive.setInvestAmount(new BigDecimal("6000"));
        when(archiveMapper.selectById(15L)).thenReturn(archive);

        BudgetEvidenceResolver resolver = new BudgetEvidenceResolver(
                budgetMapper, archiveMapper, paramMapper);

        Map<String, Object> vars = resolver.resolve(15L);

        assertThat(vars).containsEntry("BUD_READY@BUD", 1)
                .doesNotContainKey("BUD_OK@BUD")
                .containsEntry("BUD_ISSUE_STEP_APPLICABLE@BUD", 0);
    }

    @Test
    @DisplayName("覆盖倍数等于1.2按文档“大于”口径不达标，但不并入收支预算勾稽 BUD_OK")
    void coverageThresholdIsStrictAndSeparatedFromBudgetChecks() {
        BizProjectBudget row = new BizProjectBudget();
        row.setBudgetYear("2026");
        row.setOperatingIncome(new BigDecimal("12000"));
        row.setOperatingCost(new BigDecimal("4000"));
        row.setBondFinancingAmount(new BigDecimal("5000"));
        row.setBondRepayAmount(new BigDecimal("5000"));
        row.setMarketFinancingAmount(new BigDecimal("1000"));
        row.setMarketRepayAmount(new BigDecimal("1000"));
        row.setBondInterestAmount(BigDecimal.ZERO);
        row.setCumulativeBalance(new BigDecimal("2000"));
        row.setCoverageRatio(new BigDecimal("1.20"));
        when(budgetMapper.selectList(any())).thenReturn(List.of(row));
        BizProjectArchive archive = new BizProjectArchive();
        archive.setInvestAmount(new BigDecimal("6000"));
        when(archiveMapper.selectById(15L)).thenReturn(archive);

        BudgetEvidenceResolver resolver = new BudgetEvidenceResolver(
                budgetMapper, archiveMapper, paramMapper);

        Map<String, Object> vars = resolver.resolve(15L);

        assertThat(vars).containsEntry("BUD_OK@BUD", 1)
                .containsEntry("BUD_COVERAGE_OK@BUD", 0);
    }

    @Test
    @DisplayName("同一收入类型的多个专业/细分行全部参与判定，任一行失败则该收入规则不通过")
    void revenueDimensionsAreAllEvaluated() {
        BizProjectRevenueDetail tuitionA = validTuition("2026", "会计专业", "5000");
        BizProjectRevenueDetail tuitionB = validTuition("2026", "艺术专业", "9000");
        when(revenueDetailMapper.selectList(any())).thenReturn(List.of(tuitionA, tuitionB));

        BizRevenueBenchmark benchmark = new BizRevenueBenchmark();
        benchmark.setIncomeType("TUITION");
        benchmark.setStatus("ENABLED");
        benchmark.setPriceUpperLimit(new BigDecimal("6000"));
        benchmark.setMonthsMax(new BigDecimal("10"));
        when(benchmarkMapper.selectList(any())).thenReturn(List.of(benchmark));

        RevenueEvidenceResolver resolver = new RevenueEvidenceResolver(
                revenueDetailMapper, benchmarkMapper, projectMapper, paramMapper);

        Map<String, Object> vars = resolver.resolve(15L);

        assertThat(vars).containsEntry("REV09_PRESENT@REV", 1)
                .containsEntry("REV09_OK@REV", 0);
        assertThat(vars.get("REV_DETAIL_09@REV").toString())
                .contains("会计专业").contains("艺术专业");
    }

    @Test
    @DisplayName("股权分成收入按特别收入批复要求聚合")
    void equityShareRequiresApproval() {
        BizProjectRevenueDetail detail = new BizProjectRevenueDetail();
        detail.setIncomeType("EQUITY_SHARE");
        detail.setIncomeYear("2026");
        detail.setSpecialApprovalStatus(1);
        detail.setApprovalRef("股东会分红决议及主管部门备案");
        when(revenueDetailMapper.selectList(any())).thenReturn(List.of(detail));

        RevenueEvidenceResolver resolver = new RevenueEvidenceResolver(
                revenueDetailMapper, benchmarkMapper, projectMapper, paramMapper);

        Map<String, Object> vars = resolver.resolve(15L);

        assertThat(vars).containsEntry("REV_SPECIAL_APPLICABLE@REV", 1)
                .containsEntry("REV_SPECIAL_OK@REV", 1);
    }

    private BizProjectRevenueDetail validTuition(String year, String dimension, String unitPrice) {
        BizProjectRevenueDetail detail = new BizProjectRevenueDetail();
        detail.setIncomeType("TUITION");
        detail.setIncomeYear(year);
        detail.setDimensionCode(dimension);
        detail.setPriceUnit("元/人·年");
        detail.setUnitPrice(new BigDecimal(unitPrice));
        detail.setQuantity(new BigDecimal("1000"));
        detail.setServiceMonths(10);
        detail.setAnnualIncome(new BigDecimal("500"));
        detail.setPricingBasisType("OFFICIAL_PRICE");
        detail.setAuthoritativeRef(1);
        detail.setCalcNote("按1000人、10个月学年口径测算，单价为学年总价");
        return detail;
    }

    @Test
    @DisplayName("财政补贴缺少盖章状态时依据不足，不输出 OK")
    void subsidyRequiresStampedDetail() {
        BizProjectRevenueDetail detail = new BizProjectRevenueDetail();
        detail.setIncomeType("SUBSIDY");
        detail.setAnnualIncome(new BigDecimal("800"));
        when(revenueDetailMapper.selectList(any())).thenReturn(List.of(detail));
        when(benchmarkMapper.selectList(any())).thenReturn(List.of());

        RevenueEvidenceResolver resolver = new RevenueEvidenceResolver(
                revenueDetailMapper, benchmarkMapper, projectMapper, paramMapper);

        Map<String, Object> vars = resolver.resolve(15L);

        assertThat(vars).containsEntry("REV23_PRESENT@REV", 1)
                .doesNotContainKey("REV23_OK@REV");
        assertThat(vars.get("REV_DETAIL_23@REV").toString()).contains("盖章");
    }
}
