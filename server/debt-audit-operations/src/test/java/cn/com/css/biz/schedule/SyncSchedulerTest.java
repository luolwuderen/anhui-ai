package cn.com.css.biz.schedule;

import cn.com.css.biz.entity.BizSyncLock;
import cn.com.css.biz.entity.BizSyncLog;
import cn.com.css.biz.integration.IntegrationProperties;
import cn.com.css.biz.mapper.BizSyncLockMapper;
import cn.com.css.biz.service.SyncService;
import cn.com.css.system.mapper.SysParamMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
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
class SyncSchedulerTest {

    @Mock
    private SyncService syncService;
    @Mock
    private SysParamMapper paramMapper;
    @Mock
    private BizSyncLockMapper lockMapper;

    private SyncScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new SyncScheduler(syncService, paramMapper, lockMapper, new IntegrationProperties());
    }

    @Test
    @DisplayName("运行开关关闭时不取锁、不执行抽取")
    void shouldSkipWhenSwitchOff() {
        when(syncService.autoPullEnabled()).thenReturn(false);

        scheduler.autoPull();

        verifyNoInteractions(lockMapper);
        verify(syncService, never()).pull(any(), anyString());
    }

    @Test
    @DisplayName("调度锁被其他实例持有时跳过本次执行")
    void shouldSkipWhenLockedByOther() {
        when(syncService.autoPullEnabled()).thenReturn(true);
        BizSyncLock held = new BizSyncLock();
        held.setBizType(BizSyncLog.TYPE_PROJECT);
        held.setLockedBy("other-instance");
        when(lockMapper.selectOne(any(Wrapper.class))).thenReturn(held);

        scheduler.autoPull();

        verify(syncService, never()).pull(any(), anyString());
        verify(lockMapper).release(eq(BizSyncLog.TYPE_PROJECT), anyString());
    }

    @Test
    @DisplayName("取得调度锁后以 AUTO 方式抽取并释放锁")
    void shouldRunWhenLockAcquired() {
        when(syncService.autoPullEnabled()).thenReturn(true);
        AtomicReference<String> owner = new AtomicReference<>();
        doAnswer(invocation -> {
            owner.set(invocation.getArgument(1));
            return 1;
        }).when(lockMapper).acquire(eq(BizSyncLog.TYPE_PROJECT), anyString(),
                any(LocalDateTime.class), any(LocalDateTime.class));
        when(lockMapper.selectOne(any(Wrapper.class))).thenAnswer(invocation -> {
            BizSyncLock lock = new BizSyncLock();
            lock.setBizType(BizSyncLog.TYPE_PROJECT);
            lock.setLockedBy(owner.get());
            return lock;
        });

        scheduler.autoPull();

        verify(syncService).pull(null, BizSyncLog.TRIGGER_AUTO);
        verify(lockMapper).release(BizSyncLog.TYPE_PROJECT, owner.get());
    }
}
