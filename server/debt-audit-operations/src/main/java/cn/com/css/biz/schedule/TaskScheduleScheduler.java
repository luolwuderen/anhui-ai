package cn.com.css.biz.schedule;

import cn.com.css.biz.entity.BizSyncLock;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRun;
import cn.com.css.biz.mapper.BizSyncLockMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskRunMapper;
import cn.com.css.biz.service.TaskRunService;
import cn.com.css.common.tenant.TenantContext;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.Map;
import java.util.UUID;

/**
 * 任务定时触发调度：默认关闭（app.workflow.task-schedule-enabled=true 时启用）。
 *
 * <p>开关读取参数 task.schedule.enabled，扫描表达式读取 task.schedule.cron；
 * 多副本部署时通过 biz_sync_lock 抢占，取锁失败的实例跳过本次扫描。
 * 仅扫描「已发布 + 定时执行 + 已绑定启用工作流」的任务，未绑定工作流的任务不自动触发，
 * 避免内置执行器在无人看管的情况下产出结论。
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.workflow", name = "task-schedule-enabled", havingValue = "true")
public class TaskScheduleScheduler implements SchedulingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(TaskScheduleScheduler.class);
    private static final String LOCK_TYPE = "TASK_SCHEDULE";
    private static final String DEFAULT_CRON = "0 * * * * ?";
    private static final String PARAM_ENABLED = "task.schedule.enabled";
    private static final String PARAM_CRON = "task.schedule.cron";
    /** 持锁租期：超过该时长未释放则允许其他实例接管，避免实例宕机后永久阻塞。 */
    private static final int LOCK_MINUTES = 10;

    private final TaskRunService taskRunService;
    private final BizTaskMapper taskMapper;
    private final BizTaskRunMapper runMapper;
    private final SysParamMapper paramMapper;
    private final BizSyncLockMapper lockMapper;
    private final ObjectMapper objectMapper;
    private final String owner = "task-" + UUID.randomUUID();

    public TaskScheduleScheduler(TaskRunService taskRunService, BizTaskMapper taskMapper,
                                 BizTaskRunMapper runMapper, SysParamMapper paramMapper,
                                 BizSyncLockMapper lockMapper, ObjectMapper objectMapper) {
        this.taskRunService = taskRunService;
        this.taskMapper = taskMapper;
        this.runMapper = runMapper;
        this.paramMapper = paramMapper;
        this.lockMapper = lockMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        registrar.addTriggerTask(this::scan,
                triggerContext -> new CronTrigger(cronExpression()).nextExecution(triggerContext));
        log.info("任务定时触发已启用，cron={}，实例标识={}", cronExpression(), owner);
    }

    /** 调度入口：绑定默认租户后执行，异常只记录日志，不影响后续调度。 */
    void scan() {
        try {
            TenantContext.runAs(TenantContext.DEFAULT_TENANT_ID, this::runOnce);
        } catch (RuntimeException e) {
            log.warn("任务定时触发执行异常：{}", e.getMessage());
        }
    }

    private void runOnce() {
        if (!scheduleEnabled()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        try {
            lockMapper.acquire(LOCK_TYPE, owner, now, now.minusMinutes(LOCK_MINUTES));
            BizSyncLock lock = lockMapper.selectOne(new LambdaQueryWrapper<BizSyncLock>()
                    .eq(BizSyncLock::getBizType, LOCK_TYPE)
                    .last("limit 1"));
            if (lock == null || !owner.equals(lock.getLockedBy())) {
                log.info("任务定时触发未取得调度锁，本次跳过");
                return;
            }
            for (BizTask task : timerTasks()) {
                triggerIfDue(task, now);
            }
        } finally {
            lockMapper.release(LOCK_TYPE, owner);
        }
    }

    private List<BizTask> timerTasks() {
        return taskMapper.selectList(new LambdaQueryWrapper<BizTask>()
                .eq(BizTask::getPublishStatus, BizTask.STATUS_PUBLISHED)
                .eq(BizTask::getExecMode, "TIMER")
                .isNotNull(BizTask::getWorkflowId));
    }

    private void triggerIfDue(BizTask task, LocalDateTime now) {
        BizTaskRun latest = runMapper.selectLatest(task.getId());
        if (latest != null && BizTaskRun.STATUS_RUNNING.equals(latest.getStatus())) {
            log.info("任务 {} 正在执行，跳过本次定时触发", task.getId());
            return;
        }
        LocalDateTime lastStart = latest == null ? null : latest.getStartTime();
        if (!TaskScheduleCalculator.isDue(config(task.getConfigJson()), now, lastStart)) {
            return;
        }
        try {
            Long runId = taskRunService.executeScheduled(task.getId());
            log.info("定时触发任务 {} 成功，执行轮次 {}", task.getId(), runId);
        } catch (RuntimeException e) {
            log.warn("定时触发任务 {} 失败：{}", task.getId(), e.getMessage());
        }
    }

    private Map<String, Object> config(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            log.warn("任务配置解析失败，按默认频率处理：{}", e.getMessage());
            return Map.of();
        }
    }

    private boolean scheduleEnabled() {
        String value = paramValue(PARAM_ENABLED);
        return value != null && "true".equalsIgnoreCase(value.trim());
    }

    private String cronExpression() {
        String value = paramValue(PARAM_CRON);
        if (value == null || value.isBlank()) {
            return DEFAULT_CRON;
        }
        try {
            new CronTrigger(value.trim());
            return value.trim();
        } catch (IllegalArgumentException e) {
            log.warn("任务扫描表达式不可用，回落默认值：{}", value);
            return DEFAULT_CRON;
        }
    }

    private String paramValue(String key) {
        try {
            SysParam param = paramMapper.selectOne(new LambdaQueryWrapper<SysParam>()
                    .eq(SysParam::getParamKey, key)
                    .last("limit 1"));
            return param == null ? null : param.getParamValue();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
