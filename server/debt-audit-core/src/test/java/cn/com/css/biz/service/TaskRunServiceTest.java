package cn.com.css.biz.service;

import cn.com.css.biz.dto.ExecRecordProjectVO;
import cn.com.css.biz.dto.ExecRecordVO;
import cn.com.css.biz.dto.ExecTaskVO;
import cn.com.css.biz.dto.ExecWorkbenchVO;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRun;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.impl.TaskRunServiceImpl;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

@ExtendWith(MockitoExtension.class)
class TaskRunServiceTest {

    @Mock
    private TaskService taskService;
    @Mock
    private BizTaskMapper taskMapper;
    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private BizTaskProjectMapper taskProjectMapper;
    @Mock
    private BizTaskRunMapper runMapper;
    @Mock
    private BizTaskRunProjectMapper runProjectMapper;
    @Mock
    private TaskRunWorker worker;
    @Mock
    private ObjectProvider<TaskWorkflowGateway> workflowGateway;

    private TaskRunService service;

    @BeforeEach
    void setUp() {
        service = new TaskRunServiceImpl(taskService, taskMapper, projectMapper, taskProjectMapper,
                runMapper, runProjectMapper, worker, workflowGateway);
    }

    @Test
    @DisplayName("未执行任务的人工复核数量回退为任务项目数")
    void shouldFillReviewDefaultsWhenNoRun() {
        ExecTaskVO row = new ExecTaskVO();
        row.setTaskId(2L);
        row.setProjectCount(3);
        Page<ExecTaskVO> page = new Page<>(1, 10);
        page.setTotal(1);
        page.setRecords(List.of(row));
        when(taskMapper.selectExecPage(any(), eq(null), eq(null), eq(null))).thenReturn(page);

        PageResult<ExecTaskVO> result = service.page(new PageQuery(), null, null, null);

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords()).singleElement().satisfies(vo -> {
            assertThat(vo.getPassCount()).isZero();
            assertThat(vo.getResultCount()).isZero();
            assertThat(vo.getPendingReviewCount()).isEqualTo(3);
            assertThat(vo.getDoingReviewCount()).isZero();
            assertThat(vo.getDoneReviewCount()).isZero();
        });
    }

    @Test
    @DisplayName("工作台返回最近一轮轮次与项目清单")
    void shouldReturnWorkbenchWithLatestRound() {
        BizTask task = publishedTask(2L);
        BizTaskRun run = new BizTaskRun();
        run.setId(8L);
        run.setTaskId(2L);
        run.setRoundNo(2);
        run.setStatus(BizTaskRun.STATUS_RUNNING);
        when(taskService.requireAccessible(2L)).thenReturn(task);
        when(runMapper.selectLatest(2L)).thenReturn(run);
        when(projectMapper.selectRunProjects(2L)).thenReturn(List.of());

        ExecWorkbenchVO vo = service.workbench(2L);

        assertThat(vo.getName()).isEqualTo("测试任务");
        assertThat(vo.getRoundNo()).isEqualTo(2);
        assertThat(vo.getRunId()).isEqualTo(8L);
        assertThat(vo.getRunStatus()).isEqualTo("RUNNING");
        assertThat(vo.getRows()).isEmpty();
    }

    @Test
    @DisplayName("仅已发布任务可发起执行")
    void shouldRejectExecuteWhenTaskNotPublished() {
        BizTask task = publishedTask(2L);
        task.setPublishStatus(BizTask.STATUS_DISABLED);
        when(taskService.requireAccessible(2L)).thenReturn(task);

        assertThatThrownBy(() -> service.execute(2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅已发布任务可执行");
        verify(runMapper, never()).insert(any(BizTaskRun.class));
    }

    @Test
    @DisplayName("已存在执行中的轮次时不允许重复发起")
    void shouldRejectExecuteWhenRunRunning() {
        when(taskService.requireAccessible(2L)).thenReturn(publishedTask(2L));
        BizTaskRun running = new BizTaskRun();
        running.setId(1L);
        running.setStatus(BizTaskRun.STATUS_RUNNING);
        when(runMapper.selectLatest(2L)).thenReturn(running);

        assertThatThrownBy(() -> service.execute(2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("正在执行中");
        verify(runMapper, never()).insert(any(BizTaskRun.class));
    }

    @Test
    @DisplayName("发起执行创建下一轮次并为每个项目生成执行明细")
    void shouldCreateNextRoundAndRows() {
        when(taskService.requireAccessible(2L)).thenReturn(publishedTask(2L));
        when(runMapper.selectLatest(2L)).thenReturn(completedRun(2));
        when(taskProjectMapper.selectProjectIds(2L)).thenReturn(List.of(11L, 12L));
        when(runMapper.selectMaxRound(2L)).thenReturn(2);

        Long runId = service.execute(2L);

        ArgumentCaptor<BizTaskRun> runCaptor = ArgumentCaptor.forClass(BizTaskRun.class);
        verify(runMapper).insert(runCaptor.capture());
        BizTaskRun saved = runCaptor.getValue();
        assertThat(saved.getRoundNo()).isEqualTo(3);
        assertThat(saved.getStatus()).isEqualTo("RUNNING");
        assertThat(saved.getTotalCount()).isEqualTo(2);
        assertThat(runId).isEqualTo(saved.getId());

        ArgumentCaptor<BizTaskRunProject> rowCaptor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper, times(2)).insert(rowCaptor.capture());
        assertThat(rowCaptor.getAllValues())
                .extracting(BizTaskRunProject::getProjectId)
                .containsExactly(11L, 12L);
        assertThat(rowCaptor.getAllValues())
                .allSatisfy(row -> assertThat(row.getStatus()).isEqualTo("PENDING"));

        ArgumentCaptor<BizTask> taskCaptor = ArgumentCaptor.forClass(BizTask.class);
        verify(taskMapper).updateById(taskCaptor.capture());
        assertThat(taskCaptor.getValue().getExecStatus()).isEqualTo("RUNNING");
        assertThat(taskCaptor.getValue().getExecRound()).isEqualTo("第3轮（执行中）");
        verify(worker).run(saved.getId());
    }

    @Test
    @DisplayName("事件增量入口只执行仍在清单内的指定项目，并保持任务项目总数")
    void shouldCreateIncrementalRoundOnlyForScopedProjects() {
        when(taskMapper.selectById(2L)).thenReturn(publishedTask(2L));
        when(runMapper.selectLatest(2L)).thenReturn(completedRun(3));
        when(taskProjectMapper.selectProjectIds(2L)).thenReturn(List.of(11L, 12L, 13L));
        when(runMapper.selectMaxRound(2L)).thenReturn(3);

        service.executeProjectsScheduled(2L, List.of(13L, 11L, 999L, 11L));

        ArgumentCaptor<BizTaskRun> runCaptor = ArgumentCaptor.forClass(BizTaskRun.class);
        verify(runMapper).insert(runCaptor.capture());
        BizTaskRun savedRun = runCaptor.getValue();
        assertThat(savedRun.getRoundNo()).isEqualTo(4);
        assertThat(savedRun.getTotalCount()).isEqualTo(2);
        assertThat(savedRun.getExecScope()).isEqualTo(BizTaskRun.SCOPE_INCREMENTAL);

        ArgumentCaptor<BizTaskRunProject> rowCaptor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper, times(2)).insert(rowCaptor.capture());
        assertThat(rowCaptor.getAllValues())
                .extracting(BizTaskRunProject::getProjectId)
                .containsExactly(13L, 11L);

        ArgumentCaptor<BizTask> taskCaptor = ArgumentCaptor.forClass(BizTask.class);
        verify(taskMapper).updateById(taskCaptor.capture());
        assertThat(taskCaptor.getValue().getProjectCount()).isEqualTo(3);
        verify(worker).run(savedRun.getId());
    }

    @Test
    @DisplayName("增量项目均已移出清单时拒绝创建空轮次")
    void shouldRejectIncrementalRoundWhenNoBoundProject() {
        when(taskMapper.selectById(2L)).thenReturn(publishedTask(2L));
        when(taskProjectMapper.selectProjectIds(2L)).thenReturn(List.of(11L));

        assertThatThrownBy(() -> service.executeProjectsScheduled(2L, List.of(999L)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已不在任务清单");
        verify(runMapper, never()).insert(any(BizTaskRun.class));
    }

    @Test
    @DisplayName("任务未配置项目时拒绝执行")
    void shouldRejectExecuteWhenNoProject() {
        when(taskService.requireAccessible(2L)).thenReturn(publishedTask(2L));
        when(runMapper.selectLatest(2L)).thenReturn(completedRun(1));
        when(taskProjectMapper.selectProjectIds(2L)).thenReturn(List.of());

        assertThatThrownBy(() -> service.execute(2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未配置项目");
    }

    @Test
    @DisplayName("已结束的轮次不允许再次终止")
    void shouldRejectStopWhenRunFinished() {
        BizTaskRun run = new BizTaskRun();
        run.setId(9L);
        run.setTaskId(2L);
        run.setStatus(BizTaskRun.STATUS_COMPLETED);
        when(runMapper.selectById(9L)).thenReturn(run);

        assertThatThrownBy(() -> service.stop(9L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已结束");
        verify(runMapper, never()).update(any(BizTaskRun.class), any());
    }

    @Test
    @DisplayName("终止执行保留已完成结果，并把未完成项目恢复为待执行")
    void shouldStopRunningRound() {
        BizTaskRun run = new BizTaskRun();
        run.setId(9L);
        run.setTaskId(2L);
        run.setRoundNo(2);
        run.setStatus(BizTaskRun.STATUS_RUNNING);
        when(runMapper.selectById(9L)).thenReturn(run);
        when(taskService.requireAccessible(2L)).thenReturn(publishedTask(2L));
        when(runProjectMapper.selectByRunId(9L)).thenReturn(List.of(
                resultRow(BizTaskRunProject.STATUS_PASS),
                resultRow(BizTaskRunProject.STATUS_PENDING),
                resultRow(BizTaskRunProject.STATUS_FAIL)
        ));
        when(runMapper.update(any(BizTaskRun.class), any())).thenReturn(1);

        service.stop(9L);

        ArgumentCaptor<BizTaskRun> runCaptor = ArgumentCaptor.forClass(BizTaskRun.class);
        verify(runMapper).update(runCaptor.capture(), any());
        assertThat(runCaptor.getValue().getStatus()).isEqualTo("INTERRUPTED");
        assertThat(runCaptor.getValue().getPassCount()).isEqualTo(1);
        assertThat(runCaptor.getValue().getFailCount()).isEqualTo(1);
        assertThat(runCaptor.getValue().getInsufficientCount()).isZero();
        verify(runProjectMapper).resetRunning(9L);

        ArgumentCaptor<BizTask> taskCaptor = ArgumentCaptor.forClass(BizTask.class);
        verify(taskMapper).updateById(taskCaptor.capture());
        assertThat(taskCaptor.getValue().getExecStatus()).isEqualTo("INTERRUPTED");
        assertThat(taskCaptor.getValue().getExecRound()).isEqualTo("第2轮（已中断）");
    }

    @Test
    @DisplayName("执行记录按轮次倒序返回并带上项目结果")
    void shouldReturnRecords() {
        BizTaskRun run = new BizTaskRun();
        run.setId(9L);
        run.setRoundNo(2);
        run.setStatus(BizTaskRun.STATUS_COMPLETED);
        run.setTotalCount(2);
        run.setPassCount(1);
        run.setFailCount(1);
        when(taskService.requireAccessible(2L)).thenReturn(publishedTask(2L));
        when(runMapper.selectByTask(2L)).thenReturn(List.of(run));
        ExecRecordProjectVO project = new ExecRecordProjectVO();
        project.setProjectName("项目A");
        when(runProjectMapper.selectRecordProjects(9L)).thenReturn(List.of(project));

        List<ExecRecordVO> records = service.records(2L);

        assertThat(records).hasSize(1);
        assertThat(records.get(0).getRoundNo()).isEqualTo(2);
        assertThat(records.get(0).getProjects()).extracting(ExecRecordProjectVO::getProjectName)
                .containsExactly("项目A");
    }

    @Test
    @DisplayName("终止时轮次已被并发结束则提示无需终止，且不覆盖任务状态")
    void shouldRejectStopWhenConcurrentFinished() {
        BizTaskRun run = new BizTaskRun();
        run.setId(9L);
        run.setTaskId(2L);
        run.setRoundNo(2);
        run.setStatus(BizTaskRun.STATUS_RUNNING);
        when(runMapper.selectById(9L)).thenReturn(run);
        when(taskService.requireAccessible(2L)).thenReturn(publishedTask(2L));
        when(runProjectMapper.selectByRunId(9L)).thenReturn(List.of(resultRow(BizTaskRunProject.STATUS_PASS)));
        when(runMapper.update(any(BizTaskRun.class), any())).thenReturn(0);

        assertThatThrownBy(() -> service.stop(9L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已结束");
        verify(runProjectMapper, never()).resetRunning(9L);
        verify(taskMapper, never()).updateById(any(BizTask.class));
    }

    @Test
    @DisplayName("已有轮次结果的任务保留后端统计的数量")
    void shouldKeepCountsWhenRunExists() {
        ExecTaskVO row = new ExecTaskVO();
        row.setTaskId(6L);
        row.setProjectCount(4);
        row.setRoundNo(2);
        row.setRunId(77L);
        row.setConfigJson("{\"auditTier\":\"CITY\",\"scope\":{\"region\":\"合肥市\"}}");
        row.setPassCount(2);
        row.setFailCount(1);
        row.setInsufficientCount(1);
        row.setResultCount(4);
        row.setPendingReviewCount(2);
        row.setDoingReviewCount(1);
        row.setDoneReviewCount(1);
        BizTaskRun latest = new BizTaskRun();
        latest.setId(77L);
        latest.setStatus(BizTaskRun.STATUS_COMPLETED);
        latest.setStartTime(LocalDateTime.of(2026, 12, 16, 8, 30));
        latest.setEndTime(LocalDateTime.of(2026, 12, 16, 10, 42));
        when(runMapper.selectById(77L)).thenReturn(latest);
        Page<ExecTaskVO> page = new Page<>(1, 10);
        page.setTotal(1);
        page.setRecords(List.of(row));
        when(taskMapper.selectExecPage(any(), eq(null), eq(null), eq(null))).thenReturn(page);

        PageResult<ExecTaskVO> result = service.page(new PageQuery(), null, null, null);

        assertThat(result.getRecords()).singleElement().satisfies(vo -> {
            assertThat(vo.getRoundNo()).isEqualTo(2);
            assertThat(vo.getRegion()).isEqualTo("合肥市");
            assertThat(vo.getAuditTier()).isEqualTo("CITY");
            assertThat(vo.getProgress()).isEqualTo(100);
            assertThat(vo.getDurationSeconds()).isEqualTo(7920L);
            assertThat(vo.getPassCount()).isEqualTo(2);
            assertThat(vo.getInsufficientCount()).isEqualTo(1);
            assertThat(vo.getPendingReviewCount()).isEqualTo(2);
            assertThat(vo.getDoneReviewCount()).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("绑定工作流时按项目逐个提交流程，不走内置执行器")
    void shouldSubmitWorkflowWhenTaskBound() {
        BizTask task = publishedTask(2L);
        task.setWorkflowId(9L);
        when(taskService.requireAccessible(2L)).thenReturn(task);
        when(runMapper.selectLatest(2L)).thenReturn(completedRun(1));
        when(taskProjectMapper.selectProjectIds(2L)).thenReturn(List.of(11L, 12L));
        when(runMapper.selectMaxRound(2L)).thenReturn(1);
        assignRowIds();
        TaskWorkflowGateway gateway = mock(TaskWorkflowGateway.class);
        when(workflowGateway.getIfAvailable()).thenReturn(gateway);
        when(gateway.checkRunnable(9L)).thenReturn(null);
        when(gateway.submit(eq(9L), anyMap(), eq(TaskWorkflowGateway.BIZ_TYPE_TASK_RUN_PROJECT), any()))
                .thenReturn(77L, 78L);

        service.execute(2L);

        ArgumentCaptor<BizTaskRun> runCaptor = ArgumentCaptor.forClass(BizTaskRun.class);
        verify(runMapper).insert(runCaptor.capture());
        assertThat(runCaptor.getValue().getEngine()).isEqualTo(BizTaskRun.ENGINE_WORKFLOW);

        ArgumentCaptor<BizTaskRunProject> rowCaptor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper, times(4)).updateById(rowCaptor.capture());
        assertThat(rowCaptor.getAllValues())
                .anySatisfy(row -> {
                    assertThat(row.getStatus()).isEqualTo(BizTaskRunProject.STATUS_RUNNING);
                    assertThat(row.getStartTime()).isNotNull();
                });
        assertThat(rowCaptor.getAllValues())
                .extracting(BizTaskRunProject::getWorkflowRunId)
                .filteredOn(java.util.Objects::nonNull)
                .containsExactly(77L, 78L);
        verify(worker, never()).run(any());
    }

    @Test
    @DisplayName("流程绑定未启用时执行失败并如实落中断原因")
    void shouldFailRunWhenWorkflowNotRunnable() {
        BizTask task = publishedTask(2L);
        task.setWorkflowId(9L);
        when(taskService.requireAccessible(2L)).thenReturn(task);
        when(runMapper.selectLatest(2L)).thenReturn(completedRun(1));
        when(taskProjectMapper.selectProjectIds(2L)).thenReturn(List.of(11L));
        when(runMapper.selectMaxRound(2L)).thenReturn(1);
        TaskWorkflowGateway gateway = mock(TaskWorkflowGateway.class);
        when(workflowGateway.getIfAvailable()).thenReturn(gateway);
        when(gateway.checkRunnable(9L)).thenReturn("执行流程「审核流程」未启用，请先在编排页面启用后再绑定");

        assertThatThrownBy(() -> service.execute(2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未启用");

        ArgumentCaptor<BizTaskRun> runCaptor = ArgumentCaptor.forClass(BizTaskRun.class);
        verify(runMapper).updateById(runCaptor.capture());
        BizTaskRun interrupted = runCaptor.getValue();
        assertThat(interrupted.getStatus()).isEqualTo(BizTaskRun.STATUS_INTERRUPTED);
        assertThat(interrupted.getErrorMessage()).contains("未启用");
        verify(worker, never()).run(any());
    }

    @Test
    @DisplayName("项目提交异常时明细写失败原因且轮次中断")
    void shouldMarkInterruptedWhenSubmitFails() {
        BizTask task = publishedTask(2L);
        task.setWorkflowId(9L);
        when(taskService.requireAccessible(2L)).thenReturn(task);
        when(runMapper.selectLatest(2L)).thenReturn(completedRun(1));
        when(taskProjectMapper.selectProjectIds(2L)).thenReturn(List.of(11L));
        when(runMapper.selectMaxRound(2L)).thenReturn(1);
        assignRowIds();
        TaskWorkflowGateway gateway = mock(TaskWorkflowGateway.class);
        when(workflowGateway.getIfAvailable()).thenReturn(gateway);
        when(gateway.checkRunnable(9L)).thenReturn(null);
        when(gateway.submit(eq(9L), anyMap(), eq(TaskWorkflowGateway.BIZ_TYPE_TASK_RUN_PROJECT), any()))
                .thenThrow(new BizException("执行队列已满，请稍后重试"));

        assertThatThrownBy(() -> service.execute(2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("执行队列已满");

        ArgumentCaptor<BizTaskRun> runCaptor = ArgumentCaptor.forClass(BizTaskRun.class);
        verify(runMapper).updateById(runCaptor.capture());
        BizTaskRun interrupted = runCaptor.getValue();
        assertThat(interrupted.getStatus()).isEqualTo(BizTaskRun.STATUS_INTERRUPTED);
        assertThat(interrupted.getErrorMessage()).contains("执行队列已满");

        ArgumentCaptor<BizTaskRunProject> rowCaptor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper, times(2)).updateById(rowCaptor.capture());
        BizTaskRunProject failedUpdate = rowCaptor.getValue();
        assertThat(failedUpdate.getErrorMessage()).contains("执行队列已满");
        assertThat(failedUpdate.getStatus()).isEqualTo(BizTaskRunProject.STATUS_PENDING);
    }

    @Test
    @DisplayName("终止工作流轮次时逐个中断在途流程运行")
    void shouldCancelWorkflowWhenStopping() {
        BizTaskRun run = new BizTaskRun();
        run.setId(9L);
        run.setTaskId(2L);
        run.setRoundNo(2);
        run.setStatus(BizTaskRun.STATUS_RUNNING);
        when(runMapper.selectById(9L)).thenReturn(run);
        when(taskService.requireAccessible(2L)).thenReturn(publishedTask(2L));
        BizTaskRunProject running = resultRow(BizTaskRunProject.STATUS_RUNNING);
        running.setWorkflowRunId(77L);
        BizTaskRunProject finished = resultRow(BizTaskRunProject.STATUS_PASS);
        when(runProjectMapper.selectByRunId(9L)).thenReturn(List.of(running, finished));
        when(runMapper.update(any(BizTaskRun.class), any())).thenReturn(1);
        TaskWorkflowGateway gateway = mock(TaskWorkflowGateway.class);
        when(workflowGateway.getIfAvailable()).thenReturn(gateway);

        service.stop(9L);

        verify(gateway).cancel(77L);
        verify(gateway, never()).cancel(null);
    }

    @Test
    @DisplayName("定时触发入口按任务状态发起执行，不依赖登录上下文")
    void shouldExecuteScheduledRun() {
        BizTask task = publishedTask(2L);
        when(taskMapper.selectById(2L)).thenReturn(task);
        when(runMapper.selectLatest(2L)).thenReturn(completedRun(2));
        when(taskProjectMapper.selectProjectIds(2L)).thenReturn(List.of(11L));
        when(runMapper.selectMaxRound(2L)).thenReturn(2);

        service.executeScheduled(2L);

        verify(runMapper).insert(any(BizTaskRun.class));
        verify(worker).run(any());
    }

    /** 模拟数据库自增：为插入的执行明细回填主键，供按项目提交时绑定业务主键。 */
    private void assignRowIds() {
        AtomicLong seq = new AtomicLong(100);
        doAnswer(invocation -> {
            BizTaskRunProject row = invocation.getArgument(0);
            row.setId(seq.incrementAndGet());
            return 1;
        }).when(runProjectMapper).insert(any(BizTaskRunProject.class));
    }

    private BizTask publishedTask(Long id) {
        BizTask task = new BizTask();
        task.setId(id);
        task.setName("测试任务");
        task.setExecMode("AUTO");
        task.setPublishStatus(BizTask.STATUS_PUBLISHED);
        task.setExecStatus("NOT_STARTED");
        task.setProjectCount(2);
        return task;
    }

    private BizTaskRun completedRun(int roundNo) {
        BizTaskRun run = new BizTaskRun();
        run.setId(1L);
        run.setRoundNo(roundNo);
        run.setStatus(BizTaskRun.STATUS_COMPLETED);
        return run;
    }

    private BizTaskRunProject resultRow(String status) {
        BizTaskRunProject row = new BizTaskRunProject();
        row.setStatus(status);
        row.setReviewStatus("PENDING");
        return row;
    }
}
