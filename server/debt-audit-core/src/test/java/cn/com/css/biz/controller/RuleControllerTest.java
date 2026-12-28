package cn.com.css.biz.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.RuleBatchRequest;
import cn.com.css.biz.dto.RuleCategorySaveRequest;
import cn.com.css.biz.entity.BizRuleCategory;
import cn.com.css.biz.service.RuleCaseService;
import cn.com.css.biz.service.RuleService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RuleControllerTest {

    @Mock
    private RuleService ruleService;
    @Mock
    private RuleCaseService ruleCaseService;
    @InjectMocks
    private RuleController controller;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void login() {
        LoginUser user = new LoginUser(1L, "admin", "系统管理员", 1L, List.of("ADMIN"), List.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @Test
    @DisplayName("批量启用停用按勾选规则与目标状态调用服务")
    void shouldBatchUpdateStatus() {
        login();
        RuleBatchRequest request = new RuleBatchRequest();
        request.setIds(List.of(1L, 2L, 3L));
        request.setStatus("EFFECTIVE");
        when(ruleService.batchUpdateStatus(anyList(), eq("EFFECTIVE"), eq("系统管理员")))
                .thenReturn(Map.of("updated", 2, "skipped", 1));

        var response = controller.batchStatus(request);

        assertThat(response.getData().get("updated")).isEqualTo(2);
        assertThat(response.getData().get("skipped")).isEqualTo(1);
    }

    @Test
    @DisplayName("批量删除透传勾选规则并返回删除与跳过数")
    void shouldBatchDelete() {
        login();
        RuleBatchRequest request = new RuleBatchRequest();
        request.setIds(List.of(4L, 5L));
        when(ruleService.batchDelete(anyList(), eq("系统管理员")))
                .thenReturn(Map.of("deleted", 1, "skipped", 1));

        var response = controller.batchDelete(request);

        assertThat(response.getData().get("deleted")).isEqualTo(1);
        verify(ruleService).batchDelete(List.of(4L, 5L), "系统管理员");
    }

    @Test
    @DisplayName("新增规则分类透传请求与操作人")
    void shouldCreateCategory() {
        login();
        RuleCategorySaveRequest request = new RuleCategorySaveRequest();
        request.setParentId(0L);
        request.setName("收入类");
        BizRuleCategory category = new BizRuleCategory();
        category.setId(9L);
        when(ruleService.createCategory(request, "系统管理员")).thenReturn(category);

        var response = controller.createCategory(request);

        assertThat(response.getData().getId()).isEqualTo(9L);
        verify(ruleService).createCategory(request, "系统管理员");
    }

    @Test
    @DisplayName("分类写接口复用规则新增、修改、删除权限点")
    void shouldDeclareCategoryPermissions() throws Exception {
        var create = RuleController.class.getMethod("createCategory", RuleCategorySaveRequest.class);
        var update = RuleController.class.getMethod("updateCategory", Long.class, RuleCategorySaveRequest.class);
        var delete = RuleController.class.getMethod("deleteCategory", Long.class);

        assertThat(create.getAnnotation(PreAuthorize.class).value()).contains("rule:create");
        assertThat(update.getAnnotation(PreAuthorize.class).value()).contains("rule:update");
        assertThat(delete.getAnnotation(PreAuthorize.class).value()).contains("rule:delete");
    }

    @Test
    @DisplayName("批量操作分别声明启用停用与删除权限点")
    void shouldDeclareBatchPermissions() throws Exception {
        login();
        Method status = RuleController.class.getMethod("batchStatus", RuleBatchRequest.class);
        Method delete = RuleController.class.getMethod("batchDelete", RuleBatchRequest.class);

        assertThat(status.getAnnotation(PreAuthorize.class).value()).contains("rule:status");
        assertThat(delete.getAnnotation(PreAuthorize.class).value()).contains("rule:delete");
        assertThat(CurrentUserHolder.get().getRealName()).isEqualTo("系统管理员");
    }
}
