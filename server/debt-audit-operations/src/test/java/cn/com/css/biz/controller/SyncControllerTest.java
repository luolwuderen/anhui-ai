package cn.com.css.biz.controller;

import cn.com.css.biz.dto.SyncOverviewVO;
import cn.com.css.biz.service.SyncService;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SyncControllerTest {

    @Mock
    private SyncService syncService;
    @InjectMocks
    private SyncController controller;

    @Test
    @DisplayName("同步日志分页接口透传筛选条件")
    void shouldReturnLogPage() {
        when(syncService.page(org.mockito.ArgumentMatchers.any(PageQuery.class), org.mockito.ArgumentMatchers.eq("IN-2026"),
                org.mockito.ArgumentMatchers.eq("2026 年第三批次"),
                org.mockito.ArgumentMatchers.eq("INBOUND"),
                org.mockito.ArgumentMatchers.eq("SUCCESS"))).thenReturn(PageResult.of(0, List.of()));

        var response = controller.logs(new PageQuery(), "IN-2026", "2026 年第三批次", "INBOUND", "SUCCESS");

        assertThat(response.getData().getTotal()).isZero();
    }

    @Test
    @DisplayName("申报批次选项来自同步明细")
    void shouldReturnBatches() {
        when(syncService.batches()).thenReturn(List.of("2026 年第三批次"));

        var response = controller.batches();

        assertThat(response.getData()).containsExactly("2026 年第三批次");
    }

    @Test
    @DisplayName("概览接口返回待抽取与待回传数量")
    void shouldReturnOverview() {
        SyncOverviewVO overview = new SyncOverviewVO();
        overview.setPendingProjects(3);
        overview.setPendingResults(1);
        when(syncService.overview()).thenReturn(overview);

        var response = controller.overview();

        assertThat(response.getData().getPendingProjects()).isEqualTo(3);
        assertThat(response.getData().getPendingResults()).isEqualTo(1);
    }

    @Test
    @DisplayName("抽取与回传接口配置权限点及审计日志")
    void shouldDeclarePermissionAndAudit() throws Exception {
        Method pull = SyncController.class.getMethod("pull");
        assertThat(pull.getAnnotation(PreAuthorize.class).value()).contains("sync:pull");
        assertThat(pull.getAnnotation(AuditLog.class)).isNotNull();

        Method push = SyncController.class.getMethod("push");
        assertThat(push.getAnnotation(PreAuthorize.class).value()).contains("sync:push");
        assertThat(push.getAnnotation(AuditLog.class)).isNotNull();

        Method retry = SyncController.class.getMethod("retryPush");
        assertThat(retry.getAnnotation(PreAuthorize.class).value()).contains("sync:push");
        assertThat(retry.getAnnotation(AuditLog.class)).isNotNull();
    }
}
