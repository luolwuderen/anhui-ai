package cn.com.css.biz.task;

import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskTrigger;
import cn.com.css.biz.event.ProjectDataReadyEvent;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskTriggerMapper;
import cn.com.css.biz.service.TaskAutoTriggerService;
import cn.com.css.biz.service.TaskRunService;
import cn.com.css.biz.service.impl.TaskAutoTriggerServiceImpl;
import cn.com.css.biz.service.impl.TaskProjectAutoCollector;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

@ExtendWith(MockitoExtension.class)
class TaskAutoTriggerServiceTest {

    @Mock
    private BizTaskMapper taskMapper;
    @Mock
    private BizTaskTriggerMapper triggerMapper;
    @Mock
    private SysParamMapper paramMapper;
    @Mock
    private BizTaskProjectMapper taskProjectMapper;
    @Mock
    private TaskRunService taskRunService;
    @Mock
    private TaskProjectAutoCollector projectAutoCollector;

    private TaskAutoTriggerService service;

    @BeforeEach
    void setUp() {
        // 纯 Mockito 单测没有 MyBatis 启动流程，需手动初始化实体的列缓存供 Lambda 条件构造
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                BizTaskTrigger.class);
        service = new TaskAutoTriggerServiceImpl(taskMapper, triggerMapper, taskProjectMapper, paramMapper,
                taskRunService, new ObjectMapper(), projectAutoCollector);
    }

    @Test
    @DisplayName("开关关闭时不扫描任务")
    void shouldSkipWhenSwitchOff() {
        when(paramMapper.selectOne(any())).thenReturn(param("false"));

        service.onDataReady(event(ProjectDataReadyEvent.BATCH_READY));

        verify(taskMapper, never()).selectList(any());
        verify(triggerMapper, never()).insert(any(BizTaskTrigger.class));
    }

    @Test
    @DisplayName("立即触发：入队后当场派发并回写执行轮次")
    void shouldFireImmediately() {
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        when(taskMapper.selectList(any())).thenReturn(List.of(task("{\"trigger\":\"BATCH_READY\",\"delay\":\"IMMEDIATE\"}")));
        insertAssignId();
        BizTaskTrigger pending = trigger(BizTaskTrigger.STATUS_PENDING, 0);
        when(triggerMapper.selectById(101L)).thenReturn(pending);
        lenient().when(triggerMapper.update(any(), any())).thenReturn(1);
        when(taskMapper.selectById(3L)).thenReturn(task("{\"trigger\":\"BATCH_READY\"}"));
        when(taskRunService.executeScheduled(3L)).thenReturn(55L);

        service.onDataReady(event(ProjectDataReadyEvent.BATCH_READY));

        verify(taskRunService).executeScheduled(3L);
        ArgumentCaptor<BizTaskTrigger> captor = ArgumentCaptor.forClass(BizTaskTrigger.class);
        verify(triggerMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(BizTaskTrigger.STATUS_DONE);
        assertThat(captor.getValue().getRunId()).isEqualTo(55L);
    }

    @Test
    @DisplayName("延迟触发：只入队不立即执行，计划时间按延迟分钟数顺延")
    void shouldDeferWhenDelayConfigured() {
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        when(taskMapper.selectList(any())).thenReturn(List.of(
                task("{\"trigger\":\"BATCH_READY\",\"delay\":\"DELAY_5\"}")));
        ArgumentCaptor<BizTaskTrigger> captor = ArgumentCaptor.forClass(BizTaskTrigger.class);
        AtomicLong ids = new AtomicLong(200);
        doAnswer(invocation -> {
            BizTaskTrigger trigger = invocation.getArgument(0);
            trigger.setId(ids.incrementAndGet());
            return 1;
        }).when(triggerMapper).insert(captor.capture());

        service.onDataReady(event(ProjectDataReadyEvent.BATCH_READY));

        BizTaskTrigger saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(BizTaskTrigger.STATUS_PENDING);
        assertThat(saved.getDelayMinutes()).isEqualTo(5);
        assertThat(saved.getDueTime()).isAfter(LocalDateTime.now().plusMinutes(4));
        verify(taskRunService, never()).executeScheduled(any());
    }

    @Test
    @DisplayName("触发事件或执行方式不匹配时不入队")
    void shouldSkipWhenEventMismatch() {
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        when(taskMapper.selectList(any())).thenReturn(List.of(
                task("{\"trigger\":\"PROJECT_NEW\"}"),
                task("{\"trigger\":\"MATERIAL_READY\"}")));

        service.onDataReady(event(ProjectDataReadyEvent.BATCH_READY));

        verify(triggerMapper, never()).insert(any(BizTaskTrigger.class));
    }

    @Test
    @DisplayName("新项目事件先按任务范围归集，匹配到时才入队")
    void shouldCollectProjectsBeforeEnqueue() {
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        BizTask task = task("{\"trigger\":\"PROJECT_NEW\",\"delay\":\"DELAY_30\"}");
        when(taskMapper.selectList(any())).thenReturn(List.of(task));
        when(projectAutoCollector.collectDetailed(eq(task), eq(List.of(21L, 22L))))
                .thenReturn(new TaskProjectAutoCollector.CollectResult(List.of(21L), List.of(21L)));

        service.onDataReady(projectImportEvent(List.of(21L, 22L), 2));

        verify(projectAutoCollector).collectDetailed(task, List.of(21L, 22L));
        ArgumentCaptor<BizTaskTrigger> captor = ArgumentCaptor.forClass(BizTaskTrigger.class);
        verify(triggerMapper).insert(captor.capture());
        assertThat(captor.getValue().getProjectIds()).isEqualTo("[21]");
        verify(taskRunService, never()).executeScheduled(any());
    }

    @Test
    @DisplayName("新项目均不匹配任务范围时不入队")
    void shouldSkipWhenCollectorReturnsEmpty() {
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        BizTask task = task("{\"trigger\":\"PROJECT_NEW\"}");
        when(taskMapper.selectList(any())).thenReturn(List.of(task));
        when(projectAutoCollector.collectDetailed(task, List.of(99L)))
                .thenReturn(new TaskProjectAutoCollector.CollectResult(List.of(), List.of()));

        service.onDataReady(projectImportEvent(List.of(99L), 1));

        verify(triggerMapper, never()).insert(any(BizTaskTrigger.class));
        verify(taskRunService, never()).executeScheduled(any());
    }

    @Test
    @DisplayName("事件描述超过 event_batch(64) 时截断后再入库")
    void shouldTruncateEventBatch() {
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        BizTask task = task("{\"trigger\":\"PROJECT_NEW\",\"delay\":\"DELAY_30\"}");
        when(taskMapper.selectList(any())).thenReturn(List.of(task));
        when(projectAutoCollector.collectDetailed(eq(task), eq(List.of(21L))))
                .thenReturn(new TaskProjectAutoCollector.CollectResult(List.of(21L), List.of(21L)));

        ProjectDataReadyEvent event = new ProjectDataReadyEvent(
                ProjectDataReadyEvent.PROJECT_NEW, "PROJECT-IMPORT-LONG", "批".repeat(120),
                null, 1, 0, null, List.of(21L), LocalDateTime.now());
        service.onDataReady(event);

        ArgumentCaptor<BizTaskTrigger> captor = ArgumentCaptor.forClass(BizTaskTrigger.class);
        verify(triggerMapper).insert(captor.capture());
        assertThat(captor.getValue().getEventBatch()).hasSize(64);
    }

    @Test
    @DisplayName("最小项目数按范围归集数量判断，而非整批导入数量")
    void shouldApplyMinToCollectedCount() {
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        BizTask task = task("{\"trigger\":\"PROJECT_NEW\",\"delay\":\"DELAY_30\",\"min\":2}");
        when(taskMapper.selectList(any())).thenReturn(List.of(task));
        when(projectAutoCollector.collectDetailed(task, List.of(21L, 22L, 23L)))
                .thenReturn(new TaskProjectAutoCollector.CollectResult(List.of(21L), List.of(21L)));

        service.onDataReady(projectImportEvent(List.of(21L, 22L, 23L), 3));

        verify(triggerMapper, never()).insert(any(BizTaskTrigger.class));
    }

    @Test
    @DisplayName("本次事件没有新绑定项目时不入队，避免退化为重复全量执行")
    void shouldSkipWhenCollectorHasNoAddedIds() {
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        BizTask task = task("{\"trigger\":\"PROJECT_NEW\"}");
        when(taskMapper.selectList(any())).thenReturn(List.of(task));
        when(projectAutoCollector.collectDetailed(task, List.of(21L)))
                .thenReturn(new TaskProjectAutoCollector.CollectResult(List.of(21L), List.of()));

        service.onDataReady(projectImportEvent(List.of(21L), 1));

        verify(triggerMapper, never()).insert(any(BizTaskTrigger.class));
    }

    @Test
    @DisplayName("触发记录带增量项目范围时调用增量执行入口，并过滤已移出项目")
    void shouldFireIncrementalProjectScope() {
        BizTaskTrigger trigger = trigger(BizTaskTrigger.STATUS_PENDING, 0);
        trigger.setProjectIds("[21,22,999]");
        when(triggerMapper.selectById(101L)).thenReturn(trigger);
        when(triggerMapper.update(any(), any())).thenReturn(1);
        when(taskMapper.selectById(3L)).thenReturn(task("{\"trigger\":\"PROJECT_NEW\"}"));
        when(taskProjectMapper.selectProjectIds(3L)).thenReturn(List.of(21L, 22L, 23L));
        when(taskRunService.executeProjectsScheduled(3L, List.of(21L, 22L))).thenReturn(55L);

        boolean fired = service.fire(101L);

        assertThat(fired).isTrue();
        verify(taskRunService).executeProjectsScheduled(3L, List.of(21L, 22L));
        verify(taskRunService, never()).executeScheduled(any());
        ArgumentCaptor<BizTaskTrigger> captor = ArgumentCaptor.forClass(BizTaskTrigger.class);
        verify(triggerMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(BizTaskTrigger.STATUS_DONE);
        assertThat(captor.getValue().getRunId()).isEqualTo(55L);
    }

    @Test
    @DisplayName("增量项目在派发前均被移出任务清单时取消触发，不创建空轮次")
    void shouldCancelIncrementalScopeWhenNoProjectBound() {
        BizTaskTrigger trigger = trigger(BizTaskTrigger.STATUS_PENDING, 0);
        trigger.setProjectIds("[999]");
        when(triggerMapper.selectById(101L)).thenReturn(trigger);
        when(triggerMapper.update(any(), any())).thenReturn(1);
        when(taskMapper.selectById(3L)).thenReturn(task("{\"trigger\":\"PROJECT_NEW\"}"));
        when(taskProjectMapper.selectProjectIds(3L)).thenReturn(List.of(21L));

        boolean fired = service.fire(101L);

        assertThat(fired).isFalse();
        verify(taskRunService, never()).executeProjectsScheduled(any(), any());
        ArgumentCaptor<BizTaskTrigger> captor = ArgumentCaptor.forClass(BizTaskTrigger.class);
        verify(triggerMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(BizTaskTrigger.STATUS_CANCELLED);
        assertThat(captor.getValue().getMessage()).contains("移出任务清单");
    }

    @Test
    @DisplayName("同一批次重复事件按唯一键去重，不再入队")
    void shouldIgnoreDuplicateEvent() {
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        when(taskMapper.selectList(any())).thenReturn(List.of(task("{\"trigger\":\"BATCH_READY\"}")));
        when(triggerMapper.insert(any(BizTaskTrigger.class))).thenThrow(new DuplicateKeyException("dup"));

        service.onDataReady(event(ProjectDataReadyEvent.BATCH_READY));

        verify(taskRunService, never()).executeScheduled(any());
    }

    @Test
    @DisplayName("就绪项目数低于最小项目数时不触发")
    void shouldSkipWhenProjectsBelowMinimum() {
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        when(taskMapper.selectList(any())).thenReturn(List.of(
                task("{\"trigger\":\"BATCH_READY\",\"min\":5}")));

        service.onDataReady(event(ProjectDataReadyEvent.BATCH_READY));

        verify(triggerMapper, never()).insert(any(BizTaskTrigger.class));
    }

    @Test
    @DisplayName("材料补齐事件只触发项目清单包含该项目的任务")
    void shouldFireMaterialEventForCoveredProject() {
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        when(taskMapper.selectList(any())).thenReturn(List.of(task("{\"trigger\":\"MATERIAL_READY\"}")));
        when(taskProjectMapper.selectProjectIds(3L)).thenReturn(List.of(1L, 2L));
        insertAssignId();
        when(triggerMapper.selectById(any())).thenReturn(trigger(BizTaskTrigger.STATUS_PENDING, 0));
        lenient().when(triggerMapper.update(any(), any())).thenReturn(1);
        when(taskMapper.selectById(3L)).thenReturn(task("{\"trigger\":\"MATERIAL_READY\"}"));
        when(taskRunService.executeScheduled(3L)).thenReturn(77L);

        service.onDataReady(projectEvent(ProjectDataReadyEvent.MATERIAL_READY, 2L));

        verify(taskRunService).executeScheduled(3L);
    }

    @Test
    @DisplayName("材料补齐项目不在任务清单时不触发")
    void shouldSkipMaterialEventForUncoveredProject() {
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        when(taskMapper.selectList(any())).thenReturn(List.of(task("{\"trigger\":\"MATERIAL_READY\"}")));
        when(taskProjectMapper.selectProjectIds(3L)).thenReturn(List.of(2L));

        service.onDataReady(projectEvent(ProjectDataReadyEvent.MATERIAL_READY, 99L));

        verify(triggerMapper, never()).insert(any(BizTaskTrigger.class));
    }

    @Test
    @DisplayName("触发失败且策略为不重试时置为失败并写原因")
    void shouldFailWhenRetryExhausted() {
        when(triggerMapper.selectById(101L)).thenReturn(trigger(BizTaskTrigger.STATUS_PENDING, 0));
        lenient().when(triggerMapper.update(any(), any())).thenReturn(1);
        when(taskMapper.selectById(3L)).thenReturn(task("{\"trigger\":\"BATCH_READY\",\"retry\":\"NONE\"}"));
        when(taskRunService.executeScheduled(3L)).thenThrow(new BizException("任务正在执行中"));

        boolean fired = service.fire(101L);

        assertThat(fired).isFalse();
        ArgumentCaptor<BizTaskTrigger> captor = ArgumentCaptor.forClass(BizTaskTrigger.class);
        verify(triggerMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(BizTaskTrigger.STATUS_FAILED);
        assertThat(captor.getValue().getMessage()).contains("正在执行中");
    }

    @Test
    @DisplayName("触发失败且策略为 1 次重试时重新排队并延后到点时间")
    void shouldRequeueWhenRetryAllowed() {
        when(triggerMapper.selectById(101L)).thenReturn(trigger(BizTaskTrigger.STATUS_PENDING, 0));
        lenient().when(triggerMapper.update(any(), any())).thenReturn(1);
        when(taskMapper.selectById(3L)).thenReturn(task("{\"trigger\":\"BATCH_READY\",\"retry\":\"ONCE\"}"));
        when(taskRunService.executeScheduled(3L)).thenThrow(new BizException("流程提交失败"));
        when(paramMapper.selectOne(any())).thenReturn(param("10"));

        boolean fired = service.fire(101L);

        assertThat(fired).isFalse();
        ArgumentCaptor<BizTaskTrigger> captor = ArgumentCaptor.forClass(BizTaskTrigger.class);
        verify(triggerMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(BizTaskTrigger.STATUS_PENDING);
        assertThat(captor.getValue().getAttempts()).isEqualTo(1);
        assertThat(captor.getValue().getDueTime()).isAfter(LocalDateTime.now().plusMinutes(9));
    }

    @Test
    @DisplayName("任务未绑定流程时派发直接取消并写明原因")
    void shouldCancelWhenTaskNotBound() {
        when(triggerMapper.selectById(101L)).thenReturn(trigger(BizTaskTrigger.STATUS_PENDING, 0));
        lenient().when(triggerMapper.update(any(), any())).thenReturn(1);
        BizTask task = task("{\"trigger\":\"BATCH_READY\"}");
        task.setWorkflowId(null);
        when(taskMapper.selectById(3L)).thenReturn(task);

        service.fire(101L);

        ArgumentCaptor<BizTaskTrigger> captor = ArgumentCaptor.forClass(BizTaskTrigger.class);
        verify(triggerMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(BizTaskTrigger.STATUS_CANCELLED);
        assertThat(captor.getValue().getMessage()).contains("未绑定执行流程");
        verify(taskRunService, never()).executeScheduled(any());
    }

    @Test
    @DisplayName("记录已被其他实例领取时不重复派发")
    void shouldSkipWhenAlreadyClaimed() {
        when(triggerMapper.selectById(101L)).thenReturn(trigger(BizTaskTrigger.STATUS_PENDING, 0));
        when(triggerMapper.update(any(), any())).thenReturn(0);

        boolean fired = service.fire(101L);

        assertThat(fired).isFalse();
        verify(taskRunService, never()).executeScheduled(any());
    }

    private ProjectDataReadyEvent event(String type) {
        return new ProjectDataReadyEvent(type, "IN-20261217100000", "抽取 2 个项目",
                9L, 2, 0, null, LocalDateTime.now());
    }

    private ProjectDataReadyEvent projectEvent(String type, Long projectId) {
        return new ProjectDataReadyEvent(type, "PROJECT-" + projectId + "-20261217150000", "材料补齐项目",
                null, 1, 0, projectId, LocalDateTime.now());
    }

    private ProjectDataReadyEvent projectImportEvent(List<Long> projectIds, int successCount) {
        return new ProjectDataReadyEvent(ProjectDataReadyEvent.PROJECT_NEW,
                "PROJECT-IMPORT-TEST-" + projectIds.hashCode(), "导入 " + successCount + " 个项目",
                null, successCount, 0, null, projectIds, LocalDateTime.now());
    }

    private void insertAssignId() {
        AtomicLong ids = new AtomicLong(100);
        doAnswer(invocation -> {
            BizTaskTrigger trigger = invocation.getArgument(0);
            trigger.setId(ids.incrementAndGet());
            return 1;
        }).when(triggerMapper).insert(any(BizTaskTrigger.class));
    }

    private BizTaskTrigger trigger(String status, int attempts) {
        BizTaskTrigger trigger = new BizTaskTrigger();
        trigger.setId(101L);
        trigger.setTaskId(3L);
        trigger.setTriggerEvent(BizTaskTrigger.EVENT_BATCH_READY);
        trigger.setEventKey("IN-20261217100000");
        trigger.setStatus(status);
        trigger.setAttempts(attempts);
        trigger.setDueTime(LocalDateTime.now().minusMinutes(1));
        return trigger;
    }

    private BizTask task(String configJson) {
        BizTask task = new BizTask();
        task.setId(3L);
        task.setName("自动触发任务");
        task.setConfigJson(configJson);
        task.setPublishStatus(BizTask.STATUS_PUBLISHED);
        task.setExecMode("AUTO");
        task.setWorkflowId(9L);
        return task;
    }

    private SysParam param(String value) {
        SysParam param = new SysParam();
        param.setParamValue(value);
        return param;
    }
}
