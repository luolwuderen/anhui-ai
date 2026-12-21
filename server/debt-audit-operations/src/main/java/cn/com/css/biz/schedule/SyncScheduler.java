package cn.com.css.biz.schedule;

import cn.com.css.biz.entity.BizSyncLock;
import cn.com.css.biz.entity.BizSyncLog;
import cn.com.css.biz.integration.IntegrationProperties;
import cn.com.css.biz.mapper.BizSyncLockMapper;
import cn.com.css.biz.service.SyncService;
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
import java.util.UUID;

/**
 * 定时抽取调度：默认关闭（app.integration.debt.schedule-enabled=true 时启用）。
 * 运行开关读取参数 sync.pull.enabled，cron 读取参数 sync.pull.cron；
 * 多副本部署时通过 biz_sync_lock 抢占，取锁失败的实例直接跳过本次。
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.integration.debt", name = "schedule-enabled", havingValue = "true")
public class SyncScheduler implements SchedulingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(SyncScheduler.class);
    private static final String DEFAULT_CRON = "0 0/30 * * * ?";
    /** 持锁租期：超过该时长未释放则允许其他实例接管，避免实例宕机后永久阻塞。 */
    private static final int LOCK_MINUTES = 60;

    private final SyncService syncService;
    private final SysParamMapper paramMapper;
    private final BizSyncLockMapper lockMapper;
    private final IntegrationProperties properties;
    private final String owner = "sync-" + UUID.randomUUID();

    public SyncScheduler(SyncService syncService, SysParamMapper paramMapper,
                         BizSyncLockMapper lockMapper, IntegrationProperties properties) {
        this.syncService = syncService;
        this.paramMapper = paramMapper;
        this.lockMapper = lockMapper;
        this.properties = properties;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        registrar.addTriggerTask(this::autoPull,
                triggerContext -> new CronTrigger(cronExpression()).nextExecution(triggerContext));
        log.info("数据对接定时抽取已启用，cron={}，实例标识={}", cronExpression(), owner);
    }

    /** 定时入口：绑定默认租户后执行，异常仅记录日志，不影响后续调度。 */
    void autoPull() {
        try {
            TenantContext.runAs(TenantContext.DEFAULT_TENANT_ID, this::runOnce);
        } catch (RuntimeException e) {
            log.warn("定时抽取执行异常：{}", e.getMessage());
        }
    }

    private void runOnce() {
        if (!syncService.autoPullEnabled()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        try {
            lockMapper.acquire(BizSyncLog.TYPE_PROJECT, owner, now, now.minusMinutes(LOCK_MINUTES));
            BizSyncLock lock = lockMapper.selectOne(new LambdaQueryWrapper<BizSyncLock>()
                    .eq(BizSyncLock::getBizType, BizSyncLog.TYPE_PROJECT)
                    .last("limit 1"));
            if (lock == null || !owner.equals(lock.getLockedBy())) {
                log.info("定时抽取未取得调度锁，本次跳过");
                return;
            }
            syncService.pull(null, BizSyncLog.TRIGGER_AUTO);
        } finally {
            lockMapper.release(BizSyncLog.TYPE_PROJECT, owner);
        }
    }

    private String cronExpression() {
        String value = paramValue("sync.pull.cron");
        if (value == null || value.isBlank()) {
            value = properties.getPullCron();
        }
        if (value == null || value.isBlank()) {
            return DEFAULT_CRON;
        }
        try {
            new CronTrigger(value.trim());
            return value.trim();
        } catch (IllegalArgumentException e) {
            log.warn("抽取定时表达式不可用，回落默认值：{}", value);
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
