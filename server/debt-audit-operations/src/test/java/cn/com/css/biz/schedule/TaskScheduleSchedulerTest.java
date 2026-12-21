package cn.com.css.biz.schedule;

import cn.com.css.biz.entity.BizSyncLock;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRun;
import cn.com.css.biz.mapper.BizSyncLockMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskRunMapper;
import cn.com.css.biz.service.TaskRunService;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskScheduleSchedulerTest {

    @Mock
    private TaskRunService taskRunService;
    @Mock
    private BizTaskMapper taskMapper;
    @Mock
    private BizTaskRunMapper runMapper;
    @Mock
    private SysParamMapper paramMapper;
    @Mock
    private BizSyncLockMapper lockMapper;

    private TaskScheduleScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new TaskScheduleScheduler(taskRunService, taskMapper, runMapper,
                paramMapper, lockMapper, new ObjectMapper());
    }

    @Test
    @DisplayName("开关关闭时不取锁、不扫描任务")
    void shouldSkipWhenSwitchOff() {
        when(paramMapper.selectOne(any())).thenReturn(param("false"));

        scheduler.scan();

        verifyNoInteractions(lockMapper);
        verifyNoInteractions(taskMapper);
    }

    @Test
    @DisplayName("取到调度锁后对到期任务发起执行")
    void shouldTriggerDueTask() {
        AtomicReference<String> owner = new AtomicReference<>();
        doAnswer(invocation -> {
            owner.set(invocation.getArgument(1));
            return 1;
        }).when(lockMapper).acquire(eq("TASK_SCHEDULE"), anyString(), any(), any());
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        when(lockMapper.selectOne(any())).thenAnswer(invocation -> lock(owner.get()));
        when(taskMapper.selectList(any())).thenReturn(List.of(task()));
        when(runMapper.selectLatest(1L)).thenReturn(null);

        scheduler.scan();

        verify(taskRunService).executeScheduled(1L);
        verify(lockMapper).release(eq("TASK_SCHEDULE"), anyString());
    }

    @Test
    @DisplayName("调度锁被其他实例持有时本次跳过")
    void shouldSkipWhenLockHeldByOther() {
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        when(lockMapper.selectOne(any())).thenReturn(lock("other-instance"));

        scheduler.scan();

        verify(taskMapper, never()).selectList(any());
        verify(taskRunService, never()).executeScheduled(any());
    }

    @Test
    @DisplayName("轮次仍在执行时跳过本次触发")
    void shouldSkipRunningTask() {
        AtomicReference<String> owner = new AtomicReference<>();
        doAnswer(invocation -> {
            owner.set(invocation.getArgument(1));
            return 1;
        }).when(lockMapper).acquire(eq("TASK_SCHEDULE"), anyString(), any(), any());
        when(paramMapper.selectOne(any())).thenReturn(param("true"));
        when(lockMapper.selectOne(any())).thenAnswer(invocation -> lock(owner.get()));
        when(taskMapper.selectList(any())).thenReturn(List.of(task()));
        BizTaskRun running = new BizTaskRun();
        running.setId(3L);
        running.setStatus(BizTaskRun.STATUS_RUNNING);
        when(runMapper.selectLatest(1L)).thenReturn(running);

        scheduler.scan();

        verify(taskRunService, never()).executeScheduled(any());
    }

    private SysParam param(String value) {
        SysParam param = new SysParam();
        param.setParamValue(value);
        return param;
    }

    private BizSyncLock lock(String owner) {
        BizSyncLock lock = new BizSyncLock();
        lock.setBizType("TASK_SCHEDULE");
        lock.setLockedBy(owner);
        return lock;
    }

    private BizTask task() {
        BizTask task = new BizTask();
        task.setId(1L);
        task.setName("定时审核任务");
        task.setPublishStatus(BizTask.STATUS_PUBLISHED);
        task.setExecMode("TIMER");
        task.setWorkflowId(9L);
        task.setConfigJson("{\"freq\":\"CRON\",\"cron\":\"0 0 0 * * ?\"}");
        return task;
    }
}
