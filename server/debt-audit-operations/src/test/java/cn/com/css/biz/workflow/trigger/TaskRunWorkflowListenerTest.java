package cn.com.css.biz.workflow.trigger;

import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRun;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskRunMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.ReportService;
import cn.com.css.biz.service.ReviewItemFactory;
import cn.com.css.biz.service.TaskWorkflowGateway;
import cn.com.css.biz.workflow.engine.WorkflowRunResult;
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
import org.springframework.dao.DeadlockLoserDataAccessException;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskRunWorkflowListenerTest {

    @Mock
    private BizTaskRunMapper runMapper;
    @Mock
    private BizTaskRunProjectMapper runProjectMapper;
    @Mock
    private BizTaskMapper taskMapper;
    @Mock
    private ReviewItemFactory reviewItemFactory;
    @Mock
    private ReportService reportService;

    private TaskRunWorkflowListener listener;

    @BeforeEach
    void setUp() {
        // 纯 Mockito 单测没有 MyBatis 启动流程，需手动初始化实体的列缓存供 Lambda 条件构造
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                BizTaskRun.class);
        listener = new TaskRunWorkflowListener(runMapper, runProjectMapper, taskMapper,
                reviewItemFactory, reportService);
    }

    @Test
    @DisplayName("项目流程有结论时回写明细则并汇总轮次完成")
    void shouldWriteBackConclusionAndCompleteRound() {
        BizTaskRunProject first = row(301L, 11L, BizTaskRunProject.STATUS_PENDING);
        fakeRows(first, row(302L, 12L, BizTaskRunProject.STATUS_PASS));
        when(runMapper.selectById(5L)).thenReturn(run());
        when(runMapper.update(any(BizTaskRun.class), any())).thenReturn(1);
        doAnswer(invocation -> {
            BizTaskRunProject target = invocation.getArgument(0);
            target.setItemTotal(4);
            target.setConfirmedCount(0);
            target.setRiskLevel(BizTaskRunProject.RISK_HIGH);
            return null;
        }).when(reviewItemFactory).createFor(any(BizTaskRunProject.class), any());

        listener.onFinished(event(301L, WorkflowRunResult.SUCCESS, null,
                Map.of("projects", List.of(Map.of("projectId", 11L, "status", "FAIL")))));

        ArgumentCaptor<BizTaskRunProject> rowCaptor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper, times(2)).updateById(rowCaptor.capture());
        List<BizTaskRunProject> updates = rowCaptor.getAllValues();
        assertThat(updates.get(0).getStatus()).isEqualTo(BizTaskRunProject.STATUS_FAIL);
        assertThat(updates.get(0).getProgress()).isEqualTo(100);
        assertThat(updates.get(1).getItemTotal()).isEqualTo(4);
        assertThat(updates.get(1).getConfirmedCount()).isZero();
        assertThat(updates.get(1).getRiskLevel()).isEqualTo(BizTaskRunProject.RISK_HIGH);
        assertThat(first.getStatus()).isEqualTo(BizTaskRunProject.STATUS_FAIL);
        verify(reviewItemFactory).createFor(eq(first), isNull());
        verify(reportService).generateDraft(301L);

        ArgumentCaptor<BizTaskRun> runCaptor = ArgumentCaptor.forClass(BizTaskRun.class);
        verify(runMapper).update(runCaptor.capture(), any());
        assertThat(runCaptor.getValue().getStatus()).isEqualTo(BizTaskRun.STATUS_COMPLETED);
        assertThat(runCaptor.getValue().getTotalCount()).isEqualTo(2);
        assertThat(runCaptor.getValue().getPassCount()).isEqualTo(1);
        assertThat(runCaptor.getValue().getFailCount()).isEqualTo(1);
        assertThat(runCaptor.getValue().getErrorMessage()).isNull();

        ArgumentCaptor<BizTask> taskCaptor = ArgumentCaptor.forClass(BizTask.class);
        verify(taskMapper).updateById(taskCaptor.capture());
        assertThat(taskCaptor.getValue().getExecStatus()).isEqualTo("COMPLETED");
        assertThat(taskCaptor.getValue().getExecRound()).isEqualTo("第2轮（已完成）");
    }

    @Test
    @DisplayName("流程聚合风险等级覆盖审核项工厂的单规则风险汇总")
    void shouldPreferWorkflowRiskLevel() {
        BizTaskRunProject first = row(301L, 11L, BizTaskRunProject.STATUS_PENDING);
        fakeRows(first);
        when(runMapper.selectById(5L)).thenReturn(run());
        when(runMapper.update(any(BizTaskRun.class), any())).thenReturn(1);
        doAnswer(invocation -> {
            BizTaskRunProject target = invocation.getArgument(0);
            target.setItemTotal(2);
            target.setRiskLevel(BizTaskRunProject.RISK_LOW);
            return null;
        }).when(reviewItemFactory).createFor(any(BizTaskRunProject.class), any());

        listener.onFinished(event(301L, WorkflowRunResult.SUCCESS, null, Map.of(
                "riskLevel", "MEDIUM",
                "projects", List.of(Map.of("projectId", 11L, "status", "INSUFFICIENT")))));

        ArgumentCaptor<BizTaskRunProject> captor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper, times(2)).updateById(captor.capture());
        assertThat(captor.getAllValues().get(1).getRiskLevel())
                .isEqualTo(BizTaskRunProject.RISK_MID);
        assertThat(first.getRiskLevel()).isEqualTo(BizTaskRunProject.RISK_MID);
    }

    @Test
    @DisplayName("流程成功但未输出结论时只写原因，不伪造结论")
    void shouldNotInventConclusionWhenOutputMissing() {
        fakeRows(row(301L, 11L, BizTaskRunProject.STATUS_PENDING));
        when(runMapper.selectById(5L)).thenReturn(run());
        when(runMapper.update(any(BizTaskRun.class), any())).thenReturn(1);

        listener.onFinished(event(301L, WorkflowRunResult.SUCCESS, null, Map.of()));

        ArgumentCaptor<BizTaskRunProject> rowCaptor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper).updateById(rowCaptor.capture());
        assertThat(rowCaptor.getValue().getStatus()).isNull();
        assertThat(rowCaptor.getValue().getErrorMessage()).isEqualTo("流程未输出项目结论");
        verify(reviewItemFactory, never()).createFor(any(), any());
        verify(reportService, never()).generateDraft(any());

        ArgumentCaptor<BizTaskRun> runCaptor = ArgumentCaptor.forClass(BizTaskRun.class);
        verify(runMapper).update(runCaptor.capture(), any());
        assertThat(runCaptor.getValue().getStatus()).isEqualTo(BizTaskRun.STATUS_INTERRUPTED);
        assertThat(runCaptor.getValue().getErrorMessage()).contains("1 个项目未产出结论");

        ArgumentCaptor<BizTask> taskCaptor = ArgumentCaptor.forClass(BizTask.class);
        verify(taskMapper).updateById(taskCaptor.capture());
        assertThat(taskCaptor.getValue().getExecStatus()).isEqualTo("INTERRUPTED");
    }

    @Test
    @DisplayName("单个项目流程失败时写失败原因，其余项目有结论则轮次完成")
    void shouldKeepRoundCompletedWhenOnlyOneProjectFailed() {
        fakeRows(row(301L, 11L, BizTaskRunProject.STATUS_PASS),
                row(302L, 12L, BizTaskRunProject.STATUS_PENDING));
        when(runMapper.selectById(5L)).thenReturn(run());
        when(runMapper.update(any(BizTaskRun.class), any())).thenReturn(1);

        listener.onFinished(event(302L, WorkflowRunResult.FAILED, "节点 agg-1 执行失败", Map.of()));

        ArgumentCaptor<BizTaskRunProject> rowCaptor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper).updateById(rowCaptor.capture());
        assertThat(rowCaptor.getValue().getErrorMessage()).contains("节点 agg-1 执行失败");
        verify(reviewItemFactory, never()).createFor(any(), any());
        verify(reportService, never()).generateDraft(any());

        ArgumentCaptor<BizTaskRun> runCaptor = ArgumentCaptor.forClass(BizTaskRun.class);
        verify(runMapper).update(runCaptor.capture(), any());
        assertThat(runCaptor.getValue().getStatus()).isEqualTo(BizTaskRun.STATUS_COMPLETED);
        assertThat(runCaptor.getValue().getPassCount()).isEqualTo(1);
        assertThat(runCaptor.getValue().getErrorMessage()).contains("1 个项目未产出结论");
    }

    @Test
    @DisplayName("报告初稿遇到数据库死锁时退避重试并最终成功")
    void shouldRetryDraftOnDeadlock() {
        fakeRows(row(301L, 11L, BizTaskRunProject.STATUS_PENDING));
        when(runMapper.selectById(5L)).thenReturn(run());
        when(runMapper.update(any(BizTaskRun.class), any())).thenReturn(1);
        when(reportService.generateDraft(301L))
                .thenThrow(new DeadlockLoserDataAccessException("deadlock", null))
                .thenReturn(null);

        listener.onFinished(event(301L, WorkflowRunResult.SUCCESS, null,
                Map.of("projects", List.of(Map.of("projectId", 11L, "status", "PASS")))));

        verify(reportService, times(2)).generateDraft(301L);
    }

    @Test
    @DisplayName("项目已有结论时忽略重复回写")
    void shouldIgnoreWhenProjectAlreadyConcluded() {
        lenient().when(runProjectMapper.selectById(301L))
                .thenReturn(row(301L, 11L, BizTaskRunProject.STATUS_PASS));

        listener.onFinished(event(301L, WorkflowRunResult.SUCCESS, null, Map.of()));

        verify(runProjectMapper, never()).updateById(any(BizTaskRunProject.class));
        verifyNoInteractions(runMapper);
    }

    @Test
    @DisplayName("轮次已结束时不回写项目明细")
    void shouldIgnoreWhenRoundFinished() {
        lenient().when(runProjectMapper.selectById(301L))
                .thenReturn(row(301L, 11L, BizTaskRunProject.STATUS_PENDING));
        BizTaskRun finished = run();
        finished.setStatus(BizTaskRun.STATUS_INTERRUPTED);
        when(runMapper.selectById(5L)).thenReturn(finished);

        listener.onFinished(event(301L, WorkflowRunResult.SUCCESS, null, Map.of()));

        verify(runProjectMapper, never()).updateById(any(BizTaskRunProject.class));
        verify(runMapper, never()).update(any(BizTaskRun.class), any());
    }

    @Test
    @DisplayName("非任务明细绑定的运行不参与回写")
    void shouldIgnoreOtherBizType() {
        listener.onFinished(new WorkflowRunFinishedEvent(9L, 3L, "OTHER", 301L,
                WorkflowRunResult.SUCCESS, null, Map.of()));

        verifyNoInteractions(runProjectMapper);
    }

    /** 用内存列表模拟执行明细表：按主键查询与按主键更新都作用在同一份数据上，便于验证汇总逻辑。 */
    private void fakeRows(BizTaskRunProject... rows) {
        List<BizTaskRunProject> store = List.of(rows);
        lenient().when(runProjectMapper.selectByRunId(5L)).thenReturn(store);
        lenient().when(runProjectMapper.selectById(any()))
                .thenAnswer(invocation -> find(store, invocation.getArgument(0)));
        lenient().doAnswer(invocation -> {
            BizTaskRunProject patch = invocation.getArgument(0);
            BizTaskRunProject target = find(store, patch.getId());
            if (target != null) {
                if (patch.getStatus() != null) {
                    target.setStatus(patch.getStatus());
                }
                if (patch.getErrorMessage() != null) {
                    target.setErrorMessage(patch.getErrorMessage());
                }
                if (patch.getProgress() != null) {
                    target.setProgress(patch.getProgress());
                }
                if (patch.getItemTotal() != null) {
                    target.setItemTotal(patch.getItemTotal());
                }
                if (patch.getConfirmedCount() != null) {
                    target.setConfirmedCount(patch.getConfirmedCount());
                }
                if (patch.getRiskLevel() != null) {
                    target.setRiskLevel(patch.getRiskLevel());
                }
            }
            return 1;
        }).when(runProjectMapper).updateById(any(BizTaskRunProject.class));
    }

    private BizTaskRunProject find(List<BizTaskRunProject> rows, Object id) {
        return rows.stream().filter(row -> row.getId().equals(id)).findFirst().orElse(null);
    }

    /**
     * 项目运行结束事件。流程按项目逐个提交，业务主键为执行明细 ID，因此测试里显式给出两个项目。
     */
    private WorkflowRunFinishedEvent event(Long bizId, String status, String error, Map<String, Object> output) {
        return new WorkflowRunFinishedEvent(9L, 3L, TaskWorkflowGateway.BIZ_TYPE_TASK_RUN_PROJECT,
                bizId, status, error, output);
    }

    private BizTaskRun run() {
        BizTaskRun run = new BizTaskRun();
        run.setId(5L);
        run.setTaskId(2L);
        run.setRoundNo(2);
        run.setStatus(BizTaskRun.STATUS_RUNNING);
        run.setEngine(BizTaskRun.ENGINE_WORKFLOW);
        return run;
    }

    private BizTaskRunProject row(Long id, Long projectId, String status) {
        BizTaskRunProject row = new BizTaskRunProject();
        row.setId(id);
        row.setRunId(5L);
        row.setTaskId(2L);
        row.setProjectId(projectId);
        row.setStatus(status);
        row.setReviewStatus(BizTaskRunProject.REVIEW_PENDING);
        return row;
    }
}
