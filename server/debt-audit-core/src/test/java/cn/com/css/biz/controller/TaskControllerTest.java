package cn.com.css.biz.controller;

import cn.com.css.biz.dto.SaveTaskRequest;
import cn.com.css.biz.dto.TaskDetailVO;
import cn.com.css.biz.service.TaskService;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskControllerTest {

    @Mock
    private TaskService taskService;
    @InjectMocks
    private TaskController controller;

    @Test
    @DisplayName("任务列表与详情接口透传服务结果")
    void shouldReturnTaskPageAndDetail() {
        when(taskService.page(any(PageQuery.class), any(), any())).thenReturn(PageResult.of(0, List.of()));
        TaskDetailVO detail = new TaskDetailVO();
        detail.setId(1L);
        detail.setName("审核任务");
        when(taskService.detail(1L)).thenReturn(detail);

        assertThat(controller.page(new PageQuery(), null, null).getData().getTotal()).isZero();
        assertThat(controller.detail(1L).getData().getName()).isEqualTo("审核任务");
    }

    @Test
    @DisplayName("新建、编辑、发布、停用、删除接口调用服务")
    void shouldDelegateTaskActions() {
        SaveTaskRequest request = new SaveTaskRequest();
        request.setName("审核任务");
        when(taskService.create(request)).thenReturn(9L);

        assertThat(controller.create(request).getData()).isEqualTo(9L);
        controller.update(9L, request);
        controller.publish(9L);
        controller.disable(9L);
        controller.delete(9L);

        verify(taskService).update(9L, request);
        verify(taskService).publish(9L);
        verify(taskService).disable(9L);
        verify(taskService).delete(9L);
    }

    @Test
    @DisplayName("任务管理接口配置权限点及审计日志")
    void shouldDeclarePermissionsAndAudit() throws Exception {
        Method create = TaskController.class.getMethod("create", SaveTaskRequest.class);
        assertThat(create.getAnnotation(PreAuthorize.class).value()).contains("task:create");
        assertThat(create.getAnnotation(AuditLog.class)).isNotNull();

        Method publish = TaskController.class.getMethod("publish", Long.class);
        assertThat(publish.getAnnotation(PreAuthorize.class).value()).contains("task:publish");

        Method delete = TaskController.class.getMethod("delete", Long.class);
        assertThat(delete.getAnnotation(PreAuthorize.class).value()).contains("task:delete");
        assertThat(delete.getAnnotation(AuditLog.class)).isNotNull();
    }
}
