package cn.com.css.biz.task;

import cn.com.css.biz.entity.BizSyncLock;
import cn.com.css.biz.entity.BizTaskTrigger;
import cn.com.css.biz.mapper.BizSyncLockMapper;
import cn.com.css.biz.mapper.BizTaskTriggerMapper;
import cn.com.css.biz.service.TaskAutoTriggerService;
import cn.com.css.system.mapper.SysParamMapper;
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
class TaskAutoTriggerSchedulerTest {

    @Mock
    private TaskAutoTriggerService taskAutoTriggerService;
    @Mock
    private BizTaskTriggerMapper triggerMapper;
    @Mock
    private SysParamMapper paramMapper;
    @Mock
    private BizSyncLockMapper lockMapper;

    private TaskAutoTriggerScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new TaskAutoTriggerScheduler(taskAutoTriggerService, triggerMapper, paramMapper, lockMapper);
    }

    @Test
    @DisplayName("事件开关关闭时不取锁、不派发")
    void shouldSkipWhenSwitchOff() {
        when(taskAutoTriggerService.enabled()).thenReturn(false);

        scheduler.scan();

        verifyNoInteractions(lockMapper);
        verifyNoInteractions(triggerMapper);
    }

    @Test
    @DisplayName("取到派发锁后回收超时记录并派发到点任务")
    void shouldFireDueTriggers() {
        ownerAnswer();
        when(taskAutoTriggerService.enabled()).thenReturn(true);
        when(taskAutoTriggerService.requeueStaleFiring(any())).thenReturn(1);
        BizTaskTrigger due = new BizTaskTrigger();
        due.setId(7L);
        when(taskAutoTriggerService.dueTriggers(any(), any(Integer.class))).thenReturn(List.of(due));

        scheduler.scan();

        verify(taskAutoTriggerService).fire(7L);
        verify(lockMapper).release(eq("TASK_EVENT"), anyString());
    }

    @Test
    @DisplayName("派发锁被其他实例持有时本次跳过")
    void shouldSkipWhenLockHeldByOther() {
        when(taskAutoTriggerService.enabled()).thenReturn(true);
        BizSyncLock lock = new BizSyncLock();
        lock.setBizType("TASK_EVENT");
        lock.setLockedBy("other-instance");
        when(lockMapper.selectOne(any())).thenReturn(lock);

        scheduler.scan();

        verify(taskAutoTriggerService, never()).fire(any());
        verify(taskAutoTriggerService, never()).dueTriggers(any(), any(Integer.class));
    }

    /** 模拟抢锁成功：acquire 时记录实例标识，随后的锁查询返回该标识的锁记录。 */
    private void ownerAnswer() {
        AtomicReference<String> owner = new AtomicReference<>();
        doAnswer(invocation -> {
            owner.set(invocation.getArgument(1));
            return 1;
        }).when(lockMapper).acquire(eq("TASK_EVENT"), anyString(), any(), any());
        when(lockMapper.selectOne(any())).thenAnswer(invocation -> {
            BizSyncLock lock = new BizSyncLock();
            lock.setBizType("TASK_EVENT");
            lock.setLockedBy(owner.get());
            return lock;
        });
    }
}
