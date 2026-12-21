package cn.com.css.biz.task;

import cn.com.css.biz.entity.BizSyncLock;
import cn.com.css.biz.entity.BizTaskTrigger;
import cn.com.css.biz.mapper.BizSyncLockMapper;
import cn.com.css.biz.mapper.BizTaskTriggerMapper;
import cn.com.css.biz.service.TaskAutoTriggerService;
import cn.com.css.common.tenant.TenantContext;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.support.CronTrigger;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 任务事件触发派发调度：与定时执行调度同开关（app.workflow.task-schedule-enabled），
 * 每分钟领取到点的派发记录并触发执行；多副本通过 biz_sync_lock 抢占，
 * 并把因实例异常退出的「派发中」记录超时回收重新排队。
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.workflow", name = "task-schedule-enabled", havingValue = "true")
public class TaskAutoTriggerScheduler implements SchedulingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(TaskAutoTriggerScheduler.class);
    private static final String LOCK_TYPE = "TASK_EVENT";
    private static final String DEFAULT_CRON = "0 * * * * ?";
    private static final String PARAM_CRON = "task.schedule.cron";
    private static final int LOCK_MINUTES = 10;
    private static final int STALE_FIRING_MINUTES = 10;
    private static final int BATCH_SIZE = 50;

    private final TaskAutoTriggerService taskAutoTriggerService;
    private final BizTaskTriggerMapper triggerMapper;
    private final SysParamMapper paramMapper;
    private final BizSyncLockMapper lockMapper;
    private final String owner = "task-event-" + UUID.randomUUID();

    public TaskAutoTriggerScheduler(TaskAutoTriggerService taskAutoTriggerService,
                                    BizTaskTriggerMapper triggerMapper, SysParamMapper paramMapper,
                                    BizSyncLockMapper lockMapper) {
        this.taskAutoTriggerService = taskAutoTriggerService;
        this.triggerMapper = triggerMapper;
        this.paramMapper = paramMapper;
        this.lockMapper = lockMapper;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        registrar.addTriggerTask(this::scan,
                triggerContext -> new CronTrigger(cronExpression()).nextExecution(triggerContext));
        log.info("任务事件触发派发已启用，cron={}，实例标识={}", cronExpression(), owner);
    }

    /** 调度入口：绑定默认租户执行，异常只记录日志，不影响后续调度。 */
    void scan() {
        try {
            TenantContext.runAs(TenantContext.DEFAULT_TENANT_ID, this::runOnce);
        } catch (RuntimeException e) {
            log.warn("任务事件触发派发异常：{}", e.getMessage());
        }
    }

    private void runOnce() {
        if (!taskAutoTriggerService.enabled()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        try {
            lockMapper.acquire(LOCK_TYPE, owner, now, now.minusMinutes(LOCK_MINUTES));
            BizSyncLock lock = lockMapper.selectOne(new LambdaQueryWrapper<BizSyncLock>()
                    .eq(BizSyncLock::getBizType, LOCK_TYPE)
                    .last("limit 1"));
            if (lock == null || !owner.equals(lock.getLockedBy())) {
                log.info("任务事件触发未取得派发锁，本次跳过");
                return;
            }
            int requeued = taskAutoTriggerService.requeueStaleFiring(now.minusMinutes(STALE_FIRING_MINUTES));
            if (requeued > 0) {
                log.warn("回收 {} 条派发中超时记录并重新排队", requeued);
            }
            List<BizTaskTrigger> due = taskAutoTriggerService.dueTriggers(now, BATCH_SIZE);
            for (BizTaskTrigger trigger : due) {
                taskAutoTriggerService.fire(trigger.getId());
            }
        } finally {
            lockMapper.release(LOCK_TYPE, owner);
        }
    }

    private String cronExpression() {
        String value = null;
        try {
            SysParam param = paramMapper.selectOne(new LambdaQueryWrapper<SysParam>()
                    .eq(SysParam::getParamKey, PARAM_CRON)
                    .last("limit 1"));
            value = param == null ? null : param.getParamValue();
        } catch (RuntimeException e) {
            value = null;
        }
        if (value == null || value.isBlank()) {
            return DEFAULT_CRON;
        }
        try {
            new CronTrigger(value.trim());
            return value.trim();
        } catch (IllegalArgumentException e) {
            log.warn("任务事件派发表达式不可用，回落默认值：{}", value);
            return DEFAULT_CRON;
        }
    }
}
