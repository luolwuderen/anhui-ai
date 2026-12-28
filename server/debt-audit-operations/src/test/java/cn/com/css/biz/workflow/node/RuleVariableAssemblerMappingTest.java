package cn.com.css.biz.workflow.node;

import cn.com.css.biz.dto.RuleEvalResult;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectArchive;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.mapper.BizIndicatorValueMapper;
import cn.com.css.biz.mapper.BizProjectArchiveMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.rule.RuleExpressionEngine;
import cn.com.css.system.mapper.SysDictItemMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.BeforeEach;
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
class RuleVariableAssemblerMappingTest {

    @Mock
    private SysDictItemMapper dictItemMapper;
    @Mock
    private BizIndicatorValueMapper indicatorValueMapper;
    @Mock
    private BizIndicatorMapper indicatorMapper;
    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private BizProjectArchiveMapper projectArchiveMapper;
    @Mock
    private MaterialEvidenceResolver materialEvidenceResolver;
    @Mock
    private ProjectComplianceResolver complianceResolver;
    @Mock
    private BudgetEvidenceResolver budgetEvidenceResolver;
    @Mock
    private CostEvidenceResolver costEvidenceResolver;
    @Mock
    private RevenueEvidenceResolver revenueEvidenceResolver;
    @Mock
    private CurrentIssueEvidenceResolver currentIssueEvidenceResolver;

    private RuleVariableAssembler assembler;
    private final RuleExpressionEngine engine = new RuleExpressionEngine();

    @BeforeEach
    void setUp() {
        assembler = new RuleVariableAssembler(dictItemMapper, indicatorValueMapper, indicatorMapper,
                projectMapper, projectArchiveMapper, materialEvidenceResolver, complianceResolver,
                budgetEvidenceResolver, costEvidenceResolver, revenueEvidenceResolver,
                currentIssueEvidenceResolver);
        when(materialEvidenceResolver.resolve(any())).thenReturn(Map.of());
        when(complianceResolver.resolve(any())).thenReturn(Map.of());
        when(budgetEvidenceResolver.resolve(any())).thenReturn(Map.of());
        when(costEvidenceResolver.resolve(any())).thenReturn(Map.of());
        when(revenueEvidenceResolver.resolve(any())).thenReturn(Map.of());
    }

    @Test
    void shouldMapNewArchiveCodeAndEvaluateR068() {
        BizIndicator unit002 = indicator("UNIT-002", "项目总投资", "UNIT", "invest_amount");
        BizIndicator impl003 = indicator("IMPL-003", "项目总投资", "IMPL", null);
        when(indicatorMapper.selectList(any(Wrapper.class))).thenReturn(List.of(unit002, impl003));

        // 历史/模型误提取的 UNIT 值不应挡住档案权威字段。
        BizIndicatorValue staleUnit = new BizIndicatorValue();
        staleUnit.setIndicatorCode("UNIT-002");
        staleUnit.setValueText("错误的模型提取值 999 万元");
        staleUnit.setCorrected(0);
        when(indicatorValueMapper.selectList(any(Wrapper.class))).thenReturn(List.of(staleUnit));

        BizProject project = new BizProject();
        project.setId(17L);
        project.setApplyAmount(new BigDecimal("15000"));
        when(projectMapper.selectById(17L)).thenReturn(project);

        BizProjectArchive archive = new BizProjectArchive();
        archive.setProjectId(17L);
        archive.setInvestAmount(new BigDecimal("3925600"));
        when(projectArchiveMapper.selectById(17L)).thenReturn(archive);

        Map<String, Object> variables = assembler.assemble(Map.of(
                "projectId", 17L,
                "indicators", List.of(Map.of(
                        "code", "IMPL-003",
                        "value", "3,925,600.00 万元",
                        "category", "IMPL"))));

        assertThat(variables.get("UNIT-002@UNIT")).isEqualTo("3925600");
        RuleEvalResult result = engine.evaluate(
                "AMOUNT_EQ(IMPL-003@SFA, UNIT-002@UNIT)", variables);
        assertThat(result.getConclusion()).isEqualTo(RuleEvalResult.PASS);
    }

    @Test
    void shouldMapAllArchiveFieldCodesAfterV117Renumbering() {
        List<BizIndicator> indicators = List.of(
                indicator("UNIT-002", "项目总投资", "UNIT", "invest_amount"),
                indicator("UNIT-005", "项目建设状态", "UNIT", "t_project_build_status"),
                indicator("UNIT-006", "开工日期", "UNIT", "t_project_start_date"),
                indicator("UNIT-014", "计划竣工日期", "UNIT", "plan_finish_date"),
                indicator("UNIT-015", "资本金占总投资比例", "UNIT", "capital_ratio"),
                indicator("UNIT-016", "债券资金使用进度", "UNIT", "fund_usage_ratio"),
                indicator("UNIT-017", "是否用作资本金", "UNIT", "capital_flag"),
                indicator("UNIT-018", "已发行专项债金额", "UNIT", "issued_amount"));
        when(indicatorMapper.selectList(any(Wrapper.class))).thenReturn(indicators);
        when(indicatorValueMapper.selectList(any(Wrapper.class))).thenReturn(List.of());

        BizProject project = new BizProject();
        project.setId(17L);
        when(projectMapper.selectById(17L)).thenReturn(project);

        BizProjectArchive archive = new BizProjectArchive();
        archive.setProjectId(17L);
        archive.setInvestAmount(new BigDecimal("3925600"));
        archive.setBuildStatus("在建");
        archive.setStartDate("2024-01");
        archive.setPlanFinishDate("2028-06");
        archive.setCapitalRatio(new BigDecimal("20.00"));
        archive.setFundUsageRatio(new BigDecimal("0.62"));
        archive.setCapitalFlag(1);
        archive.setIssuedAmount(new BigDecimal("107000"));
        when(projectArchiveMapper.selectById(17L)).thenReturn(archive);

        Map<String, Object> variables = assembler.assemble(Map.of("projectId", 17L));

        assertThat(variables.get("UNIT-002@UNIT")).isEqualTo("3925600");
        assertThat(variables.get("UNIT-005@UNIT")).isEqualTo("在建");
        assertThat(variables.get("UNIT-006@UNIT")).isEqualTo("2024-01");
        assertThat(variables.get("UNIT-014@UNIT")).isEqualTo("2028-06");
        assertThat(variables.get("UNIT-015@UNIT")).isEqualTo("20.00");
        assertThat(variables.get("UNIT-016@UNIT")).isEqualTo("0.62");
        assertThat(variables.get("UNIT-017@UNIT")).isEqualTo("1");
        assertThat(variables.get("UNIT-018@UNIT")).isEqualTo("107000");
    }

    @Test
    void shouldMapCurrentIssueAmountAndEvaluateR065() {
        BizIndicator unit004 = indicator("UNIT-004", "本次申请/发行债券金额", "UNIT", "apply_amount");
        when(indicatorMapper.selectList(any(Wrapper.class))).thenReturn(List.of(unit004));
        when(indicatorValueMapper.selectList(any(Wrapper.class))).thenReturn(List.of());

        BizProject project = new BizProject();
        project.setId(17L);
        project.setApplyAmount(new BigDecimal("15000"));
        when(projectMapper.selectById(17L)).thenReturn(project);
        when(projectArchiveMapper.selectById(17L)).thenReturn(null);
        when(currentIssueEvidenceResolver.resolve(17L)).thenReturn(Map.of(
                "BATCH_ISSUE_AMOUNT", "15000万元",
                "BATCH_ISSUE_AMOUNT@SUP", "15000万元"));

        Map<String, Object> variables = assembler.assemble(Map.of("projectId", 17L));

        assertThat(variables.get("UNIT-004@UNIT")).isEqualTo("15000");
        assertThat(variables.get("BATCH_ISSUE_AMOUNT@SUP")).isEqualTo("15000万元");
        RuleEvalResult result = engine.evaluate(
                "AMOUNT_EQ(BATCH_ISSUE_AMOUNT@SUP, UNIT-004@UNIT)", variables);
        assertThat(result.getConclusion()).isEqualTo(RuleEvalResult.PASS);
    }

    private BizIndicator indicator(String code, String name, String category, String fieldName) {
        BizIndicator indicator = new BizIndicator();
        indicator.setCode(code);
        indicator.setName(name);
        indicator.setCategory(category);
        indicator.setFieldName(fieldName);
        indicator.setLevel(2);
        return indicator;
    }
}
