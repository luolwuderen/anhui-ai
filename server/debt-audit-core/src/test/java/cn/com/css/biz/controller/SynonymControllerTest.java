package cn.com.css.biz.controller;

import cn.com.css.biz.dto.SynonymSaveRequest;
import cn.com.css.biz.dto.SynonymTrialRequest;
import cn.com.css.biz.dto.SynonymTrialVO;
import cn.com.css.biz.entity.BizIndicatorSynonym;
import cn.com.css.biz.service.SynonymService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.system.audit.annotation.AuditLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SynonymControllerTest {

    @Mock
    private SynonymService synonymService;
    @InjectMocks
    private SynonymController controller;

    @Test
    @DisplayName("分页、概览与试算接口返回服务结果")
    void shouldReturnPageStatsAndTrial() {
        BizIndicatorSynonym group = new BizIndicatorSynonym();
        group.setIndicatorName("项目总投资");
        when(synonymService.page(any(), any(), any(), any(), any(), any()))
                .thenReturn(PageResult.of(1, List.of(group)));
        when(synonymService.stats()).thenReturn(Map.of("total", 9L, "enabled", 8L, "words", 31L));
        SynonymTrialVO trial = new SynonymTrialVO();
        trial.setMatched(true);
        SynonymTrialRequest request = new SynonymTrialRequest();
        request.setText("本项目总投资 45,300 万元");
        when(synonymService.trial(request.getText())).thenReturn(trial);

        assertThat(controller.page(new PageQuery(), null, null, null, null, null).getData().getTotal()).isEqualTo(1);
        assertThat(controller.stats().getData().get("words")).isEqualTo(31L);
        assertThat(controller.trial(request).getData().isMatched()).isTrue();
    }

    @Test
    @DisplayName("名称、编码、同义词独立查询参数透传给服务层")
    void shouldPassIndependentQueryFilters() {
        PageQuery query = new PageQuery();
        when(synonymService.page(any(), any(), any(), any(), any(), any()))
                .thenReturn(PageResult.of(0, List.of()));

        controller.page(query, null, "项目总投资", "IMPL-003", "概算", "ENABLED");

        verify(synonymService).page(query, null, "项目总投资", "IMPL-003", "概算", "ENABLED");
    }

    @Test
    @DisplayName("未配置同义词组的指标候选接口返回服务结果")
    void shouldReturnAvailableIndicatorOptions() {
        cn.com.css.biz.dto.IndicatorOptionVO option = new cn.com.css.biz.dto.IndicatorOptionVO();
        option.setId(13L);
        option.setCode("IMPL-006");
        option.setName("项目收入描述");
        when(synonymService.availableIndicators()).thenReturn(List.of(option));

        var result = controller.indicatorOptions().getData();
        assertThat(result).hasSize(1);
        assertThat(result.get(0).getId()).isEqualTo(13L);
    }

    @Test
    @DisplayName("词组增删改配置权限点及审计日志")
    void shouldDeclarePermissionsAndAudit() throws Exception {
        Method create = SynonymController.class.getMethod("create", SynonymSaveRequest.class);
        assertThat(create.getAnnotation(PreAuthorize.class).value()).contains("indicator:syn:create");
        assertThat(create.getAnnotation(AuditLog.class)).isNotNull();

        Method update = SynonymController.class.getMethod("update", Long.class, SynonymSaveRequest.class);
        assertThat(update.getAnnotation(PreAuthorize.class).value()).contains("indicator:syn:update");
        assertThat(update.getAnnotation(AuditLog.class)).isNotNull();

        Method status = SynonymController.class.getMethod("updateStatus", Long.class, String.class);
        assertThat(status.getAnnotation(PreAuthorize.class).value()).contains("indicator:syn:status");

        Method delete = SynonymController.class.getMethod("delete", Long.class);
        assertThat(delete.getAnnotation(PreAuthorize.class).value()).contains("indicator:syn:delete");
        assertThat(delete.getAnnotation(AuditLog.class)).isNotNull();

        Method trial = SynonymController.class.getMethod("trial", SynonymTrialRequest.class);
        assertThat(trial.getAnnotation(PreAuthorize.class).value()).contains("indicator:syn:test");
    }
}
