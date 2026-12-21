package cn.com.css.biz.service.impl;

import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskTrigger;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskTriggerMapper;
import cn.com.css.biz.service.TaskAutoTriggerService;
import cn.com.css.biz.service.TaskRunService;
import cn.com.css.biz.event.ProjectDataReadyEvent;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * {@link TaskAutoTriggerService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TaskAutoTriggerServiceImpl implements TaskAutoTriggerService {

    private static final String PARAM_ENABLED = "task.event.enabled";
    private static final String PARAM_RETRY_MINUTES = "task.event.retry-minutes";
    private static final String EXEC_MODE_AUTO = "AUTO";
    private static final int DEFAULT_RETRY_MINUTES = 10;

    private final BizTaskMapper taskMapper;
    private final BizTaskTriggerMapper triggerMapper;
    private final BizTaskProjectMapper taskProjectMapper;
    private final SysParamMapper paramMapper;
    private final TaskRunService taskRunService;
    private final ObjectMapper objectMapper;

    @Override
    public void onDataReady(ProjectDataReadyEvent event) {
        if (event == null || event.eventType() == null || event.eventKey() == null) {
            return;
        }
        if (!enabled()) {
            log.info("任务事件触发开关 task.event.enabled 未开启，忽略事件 {}", event.eventKey());
            return;
        }
        for (BizTask task : autoTasks()) {
            if (!matches(task, event.eventType()) || !coversProject(task, event) || !enoughProjects(task, event)) {
                continue;
            }
            Map<String, Object> config = config(task.getConfigJson());
            int delay = delayMinutes(config);
            Long triggerId = enqueue(task, event, delay);
            if (triggerId != null && delay == 0) {
                fire(triggerId);
            }
        }
    }

    @Override
    public boolean fire(Long triggerId) {
        BizTaskTrigger trigger = triggerMapper.selectById(triggerId);
        if (trigger == null || !BizTaskTrigger.STATUS_PENDING.equals(trigger.getStatus())) {
            return false;
        }
        int claimed = triggerMapper.update(null, new LambdaUpdateWrapper<BizTaskTrigger>()
                .eq(BizTaskTrigger::getId, triggerId)
                .eq(BizTaskTrigger::getStatus, BizTaskTrigger.STATUS_PENDING)
                .set(BizTaskTrigger::getStatus, BizTaskTrigger.STATUS_FIRING)
                .set(BizTaskTrigger::getUpdateTime, LocalDateTime.now()));
        if (claimed == 0) {
            return false;
        }

        BizTask task = taskMapper.selectById(trigger.getTaskId());
        if (task == null) {
            finish(triggerId, BizTaskTrigger.STATUS_CANCELLED, null, "任务已删除");
            return false;
        }
        if (!BizTask.STATUS_PUBLISHED.equals(task.getPublishStatus())) {
            finish(triggerId, BizTaskTrigger.STATUS_CANCELLED, null, "任务未发布或已停用");
            return false;
        }
        if (task.getWorkflowId() == null) {
            finish(triggerId, BizTaskTrigger.STATUS_CANCELLED, null, "任务未绑定执行流程，自动触发不生效");
            return false;
        }
        try {
            Long runId = taskRunService.executeScheduled(task.getId());
            finish(triggerId, BizTaskTrigger.STATUS_DONE, runId, null);
            log.info("任务 {} 由事件 {} 自动触发，执行轮次 {}", task.getId(), trigger.getEventKey(), runId);
            return true;
        } catch (RuntimeException e) {
            String message = e.getMessage() == null || e.getMessage().isBlank()
                    ? "自动触发执行失败" : e.getMessage();
            retryOrFail(trigger, task, message);
            return false;
        }
    }

    @Override
    public List<BizTaskTrigger> dueTriggers(LocalDateTime now, int limit) {
        return triggerMapper.selectList(new LambdaQueryWrapper<BizTaskTrigger>()
                .eq(BizTaskTrigger::getStatus, BizTaskTrigger.STATUS_PENDING)
                .le(BizTaskTrigger::getDueTime, now)
                .orderByAsc(BizTaskTrigger::getDueTime)
                .last("limit " + Math.max(1, limit)));
    }

    @Override
    public int requeueStaleFiring(LocalDateTime before) {
        return triggerMapper.update(null, new LambdaUpdateWrapper<BizTaskTrigger>()
                .eq(BizTaskTrigger::getStatus, BizTaskTrigger.STATUS_FIRING)
                .lt(BizTaskTrigger::getUpdateTime, before)
                .set(BizTaskTrigger::getStatus, BizTaskTrigger.STATUS_PENDING)
                .set(BizTaskTrigger::getUpdateTime, LocalDateTime.now()));
    }

    @Override
    public boolean enabled() {
        String value = paramValue(PARAM_ENABLED);
        return value == null || "true".equalsIgnoreCase(value.trim());
    }

    private Long enqueue(BizTask task, ProjectDataReadyEvent event, int delay) {
        BizTaskTrigger trigger = new BizTaskTrigger();
        trigger.setTaskId(task.getId());
        trigger.setTriggerEvent(event.eventType());
        trigger.setEventKey(event.eventKey());
        trigger.setEventBatch(event.eventBatch());
        trigger.setDelayMinutes(delay);
        trigger.setDueTime(LocalDateTime.now().plusMinutes(delay));
        trigger.setStatus(BizTaskTrigger.STATUS_PENDING);
        trigger.setAttempts(0);
        trigger.setCreateTime(LocalDateTime.now());
        try {
            triggerMapper.insert(trigger);
            return trigger.getId();
        } catch (DuplicateKeyException e) {
            log.info("任务 {} 已存在事件 {} 的派发记录，跳过重复触发", task.getId(), event.eventKey());
            return null;
        }
    }

    private void finish(Long triggerId, String status, Long runId, String message) {
        BizTaskTrigger update = new BizTaskTrigger();
        update.setId(triggerId);
        update.setStatus(status);
        update.setRunId(runId);
        update.setMessage(truncate(message));
        update.setFireTime(LocalDateTime.now());
        update.setUpdateTime(LocalDateTime.now());
        triggerMapper.updateById(update);
    }

    private void retryOrFail(BizTaskTrigger trigger, BizTask task, String message) {
        int attempts = (trigger.getAttempts() == null ? 0 : trigger.getAttempts()) + 1;
        int maxRetry = switch (text(config(task.getConfigJson()).get("retry"), "NONE")) {
            case "ONCE" -> 1;
            case "TWICE" -> 2;
            default -> 0;
        };
        BizTaskTrigger update = new BizTaskTrigger();
        update.setId(trigger.getId());
        update.setAttempts(attempts);
        update.setMessage(truncate(message));
        update.setUpdateTime(LocalDateTime.now());
        if (attempts <= maxRetry) {
            int interval = paramInt(PARAM_RETRY_MINUTES, DEFAULT_RETRY_MINUTES);
            update.setStatus(BizTaskTrigger.STATUS_PENDING);
            update.setDueTime(LocalDateTime.now().plusMinutes(interval));
            log.warn("任务 {} 自动触发失败，{} 分钟后重试（第 {}/{} 次）：{}",
                    task.getId(), interval, attempts, maxRetry, message);
        } else {
            update.setStatus(BizTaskTrigger.STATUS_FAILED);
            update.setFireTime(LocalDateTime.now());
            log.warn("任务 {} 自动触发失败且重试已用尽：{}", task.getId(), message);
        }
        triggerMapper.updateById(update);
    }

    private List<BizTask> autoTasks() {
        return taskMapper.selectList(new LambdaQueryWrapper<BizTask>()
                .eq(BizTask::getPublishStatus, BizTask.STATUS_PUBLISHED)
                .eq(BizTask::getExecMode, EXEC_MODE_AUTO)
                .isNotNull(BizTask::getWorkflowId));
    }

    private boolean matches(BizTask task, String eventType) {
        String trigger = text(config(task.getConfigJson()).get("trigger"),
                BizTaskTrigger.EVENT_BATCH_READY);
        return trigger.equals(eventType);
    }

    /** 项目级事件（申报材料补齐）只触发项目清单包含该项目的任务；批次级事件不限。 */
    private boolean coversProject(BizTask task, ProjectDataReadyEvent event) {
        if (event.projectId() == null) {
            return true;
        }
        List<Long> projectIds = taskProjectMapper.selectProjectIds(task.getId());
        boolean covered = projectIds != null && projectIds.contains(event.projectId());
        if (!covered) {
            log.debug("任务 {} 项目清单不含项目 {}，跳过材料补齐事件", task.getId(), event.projectId());
        }
        return covered;
    }

    /** 最小项目数约束：任务配置了 min 时，本次就绪项目数不足则不触发。 */
    private boolean enoughProjects(BizTask task, ProjectDataReadyEvent event) {
        Object min = config(task.getConfigJson()).get("min");
        if (min == null) {
            return true;
        }
        int threshold;
        try {
            threshold = Integer.parseInt(min.toString().trim());
        } catch (NumberFormatException e) {
            return true;
        }
        if (threshold <= 0) {
            return true;
        }
        if (event.successCount() < threshold) {
            log.info("任务 {} 配置最小项目数 {}，本次就绪 {} 个，暂不触发",
                    task.getId(), threshold, event.successCount());
            return false;
        }
        return true;
    }

    private int delayMinutes(Map<String, Object> config) {
        return switch (text(config.get("delay"), "IMMEDIATE")) {
            case "DELAY_5" -> 5;
            case "DELAY_30" -> 30;
            default -> 0;
        };
    }

    private Map<String, Object> config(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            log.warn("任务配置解析失败，按默认触发配置处理：{}", e.getMessage());
            return Map.of();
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

    private int paramInt(String key, int fallback) {
        String value = paramValue(key);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            return parsed > 0 ? parsed : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private String text(Object value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? fallback : text;
    }

    private String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }
}
