package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ExecRecordProjectVO;
import cn.com.css.biz.dto.ExecRecordVO;
import cn.com.css.biz.dto.ExecTaskVO;
import cn.com.css.biz.dto.ExecWorkbenchVO;
import cn.com.css.biz.service.TaskRunService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskRunControllerTest {

    @Mock
    private TaskRunService taskRunService;

    private TaskRunController controller;

    @BeforeEach
    void setUp() {
        controller = new TaskRunController(taskRunService);
    }

    @Test
    @DisplayName("执行任务列表把筛选条件透传给服务层")
    void shouldPassFiltersToOverview() {
        PageQuery query = new PageQuery();
        ExecTaskVO row = new ExecTaskVO();
        row.setTaskId(2L);
        when(taskRunService.page(query, "在建", "PUBLISHED", "RUNNING"))
                .thenReturn(PageResult.of(1, List.of(row)));

        Result<PageResult<ExecTaskVO>> result = controller.overview(query, "在建", "PUBLISHED", "RUNNING");

        assertThat(result.getCode()).isZero();
        assertThat(result.getData().getTotal()).isEqualTo(1);
        assertThat(result.getData().getRecords()).extracting(ExecTaskVO::getTaskId).containsExactly(2L);
        verify(taskRunService).page(query, "在建", "PUBLISHED", "RUNNING");
    }

    @Test
    @DisplayName("执行工作台返回任务与项目清单")
    void shouldReturnWorkbench() {
        ExecWorkbenchVO vo = new ExecWorkbenchVO();
        vo.setTaskId(2L);
        vo.setRoundNo(2);
        when(taskRunService.workbench(2L)).thenReturn(vo);

        Result<ExecWorkbenchVO> result = controller.workbench(2L);

        assertThat(result.getData().getTaskId()).isEqualTo(2L);
        assertThat(result.getData().getRoundNo()).isEqualTo(2);
    }

    @Test
    @DisplayName("执行记录返回轮次与项目结果")
    void shouldReturnRecords() {
        ExecRecordVO record = new ExecRecordVO();
        record.setRunId(9L);
        ExecRecordProjectVO project = new ExecRecordProjectVO();
        project.setProjectName("项目A");
        record.setProjects(List.of(project));
        when(taskRunService.records(2L)).thenReturn(List.of(record));

        Result<List<ExecRecordVO>> result = controller.records(2L);

        assertThat(result.getData()).hasSize(1);
        assertThat(result.getData().get(0).getProjects()).extracting(ExecRecordProjectVO::getProjectName)
                .containsExactly("项目A");
    }

    @Test
    @DisplayName("发起执行返回新建轮次ID")
    void shouldReturnRunIdWhenExecute() {
        when(taskRunService.execute(2L)).thenReturn(9L);

        Result<Long> result = controller.execute(2L);

        assertThat(result.getCode()).isZero();
        assertThat(result.getData()).isEqualTo(9L);
        verify(taskRunService).execute(2L);
    }

    @Test
    @DisplayName("终止执行调用服务并返回成功")
    void shouldStopRun() {
        Result<Void> result = controller.stop(9L);

        assertThat(result.getCode()).isZero();
        verify(taskRunService).stop(9L);
    }

    @Test
    @DisplayName("执行监控接口按原型要求挂载权限点与审计日志")
    void shouldDeclareAuthoritiesAndAuditLog() throws Exception {
        assertAuthority("overview", "hasAuthority('exec:list')",
                PageQuery.class, String.class, String.class, String.class);
        assertAuthority("workbench", "hasAuthority('exec:list')", Long.class);
        assertAuthority("records", "hasAuthority('exec:list')", Long.class);
        assertAuthority("execute", "hasAuthority('exec:run')", Long.class);
        assertAuthority("stop", "hasAuthority('exec:stop')", Long.class);

        Method execute = TaskRunController.class.getMethod("execute", Long.class);
        Method stop = TaskRunController.class.getMethod("stop", Long.class);
        assertThat(execute.getAnnotation(AuditLog.class).module()).isEqualTo("任务执行监控");
        assertThat(execute.getAnnotation(AuditLog.class).action()).isEqualTo("执行任务");
        assertThat(stop.getAnnotation(AuditLog.class).action()).isEqualTo("终止执行");
    }

    private void assertAuthority(String methodName, String expression, Class<?>... parameterTypes)
            throws Exception {
        Method method = TaskRunController.class.getMethod(methodName, parameterTypes);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);
        assertThat(preAuthorize).as(methodName).isNotNull();
        assertThat(preAuthorize.value()).isEqualTo(expression);
    }
}
