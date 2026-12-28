package cn.com.css.biz.service;

import cn.com.css.biz.dto.ProjectBudgetSaveRequest;
import cn.com.css.biz.dto.ProjectFinanceVO;
import cn.com.css.biz.dto.ProjectRevenueSaveRequest;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectBudget;
import cn.com.css.biz.entity.BizProjectRevenueDetail;
import cn.com.css.biz.mapper.BizProjectBudgetMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizProjectRevenueDetailMapper;
import cn.com.css.biz.service.impl.ProjectFinanceServiceImpl;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectFinanceServiceTest {

    @Mock private BizProjectMapper projectMapper;
    @Mock private BizProjectBudgetMapper budgetMapper;
    @Mock private BizProjectRevenueDetailMapper revenueMapper;
    @Mock private SysDictItemMapper dictItemMapper;

    private ProjectFinanceService service;

    @BeforeEach
    void setUp() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, BizProject.class);
        TableInfoHelper.initTableInfo(assistant, BizProjectBudget.class);
        TableInfoHelper.initTableInfo(assistant, BizProjectRevenueDetail.class);

        service = new ProjectFinanceServiceImpl(projectMapper, budgetMapper, revenueMapper, dictItemMapper);
        lenient().when(projectMapper.selectById(7L)).thenReturn(project());
        SysDictItem incomeType = dictItem("revenue_income_type", "TUITION");
        SysDictItem basis = dictItem("revenue_pricing_basis", "OFFICIAL_PRICE");
        lenient().when(dictItemMapper.selectListWithTenantFallback(any()))
                .thenReturn(List.of(incomeType, basis));
    }

    @Test
    @DisplayName("财务明细按年度和收入类型排序返回")
    void shouldReturnFinanceDetail() {
        BizProjectBudget budget = new BizProjectBudget();
        budget.setBudgetYear("2026");
        BizProjectRevenueDetail revenue = new BizProjectRevenueDetail();
        revenue.setIncomeType("TUITION");
        when(budgetMapper.selectList(any())).thenReturn(List.of(budget));
        when(revenueMapper.selectList(any())).thenReturn(List.of(revenue));

        ProjectFinanceVO vo = service.detail(7L);

        assertThat(vo.getProjectCode()).isEqualTo("P-7");
        assertThat(vo.getBudgets()).hasSize(1);
        assertThat(vo.getRevenues().get(0).getIncomeType()).isEqualTo("TUITION");
    }

    @Test
    @DisplayName("新年份预算直接新增并保留金额字段")
    void shouldInsertBudgetWhenYearMissing() {
        when(budgetMapper.selectOne(any())).thenReturn(null);

        BizProjectBudget saved = new BizProjectBudget();
        saved.setId(11L);
        when(budgetMapper.insert(any(BizProjectBudget.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, BizProjectBudget.class).setId(11L);
            return 1;
        });
        when(budgetMapper.selectById(11L)).thenReturn(saved);

        ProjectBudgetSaveRequest request = new ProjectBudgetSaveRequest();
        request.setBudgetYear("2027");
        request.setOperatingIncome(new BigDecimal("1200.50"));
        request.setCoverageRatio(new BigDecimal("1.23"));

        BizProjectBudget result = service.saveBudget(7L, request);

        assertThat(result.getId()).isEqualTo(11L);
        ArgumentCaptor<BizProjectBudget> captor = ArgumentCaptor.forClass(BizProjectBudget.class);
        verify(budgetMapper).insert(captor.capture());
        assertThat(captor.getValue().getProjectId()).isEqualTo(7L);
        assertThat(captor.getValue().getBudgetYear()).isEqualTo("2027");
        assertThat(captor.getValue().getOperatingIncome()).isEqualByComparingTo("1200.50");
    }

    @Test
    @DisplayName("收入类型必须来自 23 类字典，合法明细按自然键新增")
    void shouldValidateIncomeTypeAndInsertRevenue() {
        when(revenueMapper.selectList(any())).thenReturn(List.of());
        BizProjectRevenueDetail saved = new BizProjectRevenueDetail();
        saved.setId(21L);
        when(revenueMapper.insert(any(BizProjectRevenueDetail.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, BizProjectRevenueDetail.class).setId(21L);
            return 1;
        });
        when(revenueMapper.selectById(21L)).thenReturn(saved);

        ProjectRevenueSaveRequest request = revenueRequest("TUITION", "2026");
        request.setPricingBasisType("OFFICIAL_PRICE");
        request.setServiceMonths(10);

        BizProjectRevenueDetail result = service.saveRevenue(7L, request);

        assertThat(result.getId()).isEqualTo(21L);
        ArgumentCaptor<BizProjectRevenueDetail> captor = ArgumentCaptor.forClass(BizProjectRevenueDetail.class);
        verify(revenueMapper).insert(captor.capture());
        assertThat(captor.getValue().getIncomeType()).isEqualTo("TUITION");
        assertThat(captor.getValue().getPricingBasisType()).isEqualTo("OFFICIAL_PRICE");
        assertThat(captor.getValue().getDimensionCode()).isNull();
    }

    @Test
    @DisplayName("编辑预算年度撞到其他年度行时拒绝，避免产生重复自然键")
    void shouldRejectBudgetUpdateWhenYearDuplicated() {
        BizProjectBudget own = new BizProjectBudget();
        own.setId(3L);
        own.setProjectId(7L);
        BizProjectBudget other = new BizProjectBudget();
        other.setId(4L);
        other.setProjectId(7L);
        other.setBudgetYear("2027");
        when(budgetMapper.selectById(3L)).thenReturn(own);
        when(budgetMapper.selectOne(any())).thenReturn(other);

        ProjectBudgetSaveRequest request = new ProjectBudgetSaveRequest();
        request.setId(3L);
        request.setBudgetYear("2027");

        assertThatThrownBy(() -> service.saveBudget(7L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("年度预算已存在");
    }

    @Test
    @DisplayName("编辑收入类型/年度/维度撞到其他明细时拒绝，避免产生重复自然键")
    void shouldRejectRevenueUpdateWhenNaturalKeyDuplicated() {
        BizProjectRevenueDetail own = new BizProjectRevenueDetail();
        own.setId(21L);
        own.setProjectId(7L);
        BizProjectRevenueDetail other = new BizProjectRevenueDetail();
        other.setId(22L);
        other.setProjectId(7L);
        other.setIncomeType("TUITION");
        other.setIncomeYear("2026");
        when(revenueMapper.selectById(21L)).thenReturn(own);
        when(revenueMapper.selectList(any())).thenReturn(List.of(other));

        ProjectRevenueSaveRequest request = revenueRequest("TUITION", "2026");
        request.setId(21L);

        assertThatThrownBy(() -> service.saveRevenue(7L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("明细已存在");
    }

    @Test
    @DisplayName("非 23 类收入编码被拒绝，且不写库")
    void shouldRejectUnknownIncomeType() {
        ProjectRevenueSaveRequest request = revenueRequest("NOT_A_TYPE", "2026");

        assertThatThrownBy(() -> service.saveRevenue(7L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("NOT_A_TYPE");
        verify(revenueMapper, never()).insert(any(BizProjectRevenueDetail.class));
    }

    @Test
    @DisplayName("计费月份超出 1-12 被拒绝")
    void shouldRejectInvalidServiceMonths() {
        ProjectRevenueSaveRequest request = revenueRequest("TUITION", "2026");
        request.setServiceMonths(13);

        assertThatThrownBy(() -> service.saveRevenue(7L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("1—12");
    }

    @Test
    @DisplayName("删除其他项目的预算行被拒绝")
    void shouldRejectCrossProjectBudgetDelete() {
        BizProjectBudget row = new BizProjectBudget();
        row.setId(3L);
        row.setProjectId(99L);
        when(budgetMapper.selectById(3L)).thenReturn(row);

        assertThatThrownBy(() -> service.deleteBudget(7L, 3L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不属于当前项目");
        verify(budgetMapper, never()).deleteById(anyLong());
    }

    private ProjectRevenueSaveRequest revenueRequest(String type, String year) {
        ProjectRevenueSaveRequest request = new ProjectRevenueSaveRequest();
        request.setIncomeType(type);
        request.setIncomeYear(year);
        request.setAnnualIncome(new BigDecimal("800"));
        return request;
    }

    private SysDictItem dictItem(String typeCode, String code) {
        SysDictItem item = new SysDictItem();
        item.setTypeCode(typeCode);
        item.setCode(code);
        return item;
    }

    private BizProject project() {
        BizProject project = new BizProject();
        project.setId(7L);
        project.setProjectCode("P-7");
        project.setProjectName("第七项目");
        return project;
    }
}
