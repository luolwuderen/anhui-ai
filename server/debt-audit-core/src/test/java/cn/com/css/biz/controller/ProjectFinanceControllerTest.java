package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ProjectBudgetSaveRequest;
import cn.com.css.biz.dto.ProjectFinanceVO;
import cn.com.css.biz.dto.ProjectRevenueSaveRequest;
import cn.com.css.biz.entity.BizProjectBudget;
import cn.com.css.biz.entity.BizProjectRevenueDetail;
import cn.com.css.biz.service.ProjectFinanceService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectFinanceControllerTest {

    @Mock
    private ProjectFinanceService financeService;

    @InjectMocks
    private ProjectFinanceController controller;

    @Test
    @DisplayName("查询和保存预算/收入明细委托服务")
    void shouldDelegateFinanceOperations() {
        ProjectFinanceVO detail = new ProjectFinanceVO();
        when(financeService.detail(7L)).thenReturn(detail);
        BizProjectBudget budget = new BizProjectBudget();
        when(financeService.saveBudget(7L, new ProjectBudgetSaveRequest())).thenReturn(budget);
        BizProjectRevenueDetail revenue = new BizProjectRevenueDetail();
        when(financeService.saveRevenue(7L, new ProjectRevenueSaveRequest())).thenReturn(revenue);

        assertThat(controller.detail(7L).getData()).isSameAs(detail);
        assertThat(controller.saveBudget(7L, new ProjectBudgetSaveRequest()).getData()).isSameAs(budget);
        assertThat(controller.saveRevenue(7L, new ProjectRevenueSaveRequest()).getData()).isSameAs(revenue);

        controller.deleteBudget(7L, 11L);
        controller.deleteRevenue(7L, 21L);
        verify(financeService).deleteBudget(7L, 11L);
        verify(financeService).deleteRevenue(7L, 21L);
    }

    @Test
    @DisplayName("财务明细读接口对相关业务角色开放，写接口要求 project:finance")
    void shouldDeclareAuthorities() throws Exception {
        PreAuthorize read = method("detail", Long.class).getAnnotation(PreAuthorize.class);
        PreAuthorize budget = method("saveBudget", Long.class, ProjectBudgetSaveRequest.class)
                .getAnnotation(PreAuthorize.class);
        PreAuthorize revenue = method("saveRevenue", Long.class, ProjectRevenueSaveRequest.class)
                .getAnnotation(PreAuthorize.class);
        PreAuthorize deleteBudget = method("deleteBudget", Long.class, Long.class)
                .getAnnotation(PreAuthorize.class);

        assertThat(read.value()).contains("review:workbench", "exec:list", "task:list");
        assertThat(budget.value()).isEqualTo("hasAuthority('project:finance')");
        assertThat(revenue.value()).isEqualTo("hasAuthority('project:finance')");
        assertThat(deleteBudget.value()).isEqualTo("hasAuthority('project:finance')");
    }

    private Method method(String name, Class<?>... types) throws NoSuchMethodException {
        return ProjectFinanceController.class.getMethod(name, types);
    }
}
