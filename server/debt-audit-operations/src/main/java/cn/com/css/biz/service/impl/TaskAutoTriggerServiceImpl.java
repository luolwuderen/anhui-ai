package cn.com.css.biz.service.impl;

import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskTrigger;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskTriggerMapper;
import cn.com.css.biz.service.TaskAutoTriggerService;
import cn.com.css.biz.service.TaskRunService;
import cn.com.css.biz.event.ProjectDataReadyEvent;
import cn.com.css.common.exception.BizException;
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
import java.util.Objects;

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
    private final TaskProjectAutoCollector projectAutoCollector;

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
            if (!matches(task, event.eventType())) {
                continue;
            }

            int matchedProjectCount;
            List<Long> incrementalProjectIds = null;
            if (ProjectDataReadyEvent.PROJECT_NEW.equals(event.eventType())
                    && !event.effectiveProjectIds().isEmpty()) {
                // 按任务范围动态归集新项目；无范围的手工清单任务只匹配已在清单中的项目。
                TaskProjectAutoCollector.CollectResult collectResult = projectAutoCollector.collectDetailed(
                        task, event.effectiveProjectIds());
                if (collectResult.matchedIds().isEmpty()) {
                    log.debug("任务 {} 的项目范围未覆盖本次入库项目，跳过事件 {}", task.getId(), event.eventKey());
                    continue;
                }
                if (collectResult.addedIds().isEmpty()) {
                    log.info("任务 {} 的本次事件项目均已在清单中，无新增执行范围，跳过事件 {}",
                            task.getId(), event.eventKey());
                    continue;
                }
                incrementalProjectIds = collectResult.addedIds();
                matchedProjectCount = incrementalProjectIds.size();
            } else {
                if (!coversProject(task, event)) {
                    continue;
                }
                matchedProjectCount = event.projectId() == null ? 0 : 1;
            }

            if (!enoughProjects(task, event, matchedProjectCount)) {
                continue;
            }
            Map<String, Object> config = config(task.getConfigJson());
            int delay = delayMinutes(config);
            Long triggerId = enqueue(task, event, delay, incrementalProjectIds);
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

        List<Long> scopeProjectIds;
        try {
            scopeProjectIds = parseProjectIds(trigger.getProjectIds());
        } catch (RuntimeException e) {
            finish(triggerId, BizTaskTrigger.STATUS_FAILED, null, "触发项目范围解析失败：" + e.getMessage());
            return false;
        }

        if (scopeProjectIds != null) {
            List<Long> boundProjectIds = taskProjectMapper.selectProjectIds(task.getId());
            List<Long> activeProjectIds = scopeProjectIds.stream()
                    .filter(id -> boundProjectIds != null && boundProjectIds.contains(id))
                    .distinct()
                    .toList();
            if (activeProjectIds.isEmpty()) {
                finish(triggerId, BizTaskTrigger.STATUS_CANCELLED, null, "本次新增项目已移出任务清单，无需执行");
                return false;
            }
            scopeProjectIds = activeProjectIds;
        }

        try {
            Long runId = scopeProjectIds == null
                    ? taskRunService.executeScheduled(task.getId())
                    : taskRunService.executeProjectsScheduled(task.getId(), scopeProjectIds);
            finish(triggerId, BizTaskTrigger.STATUS_DONE, runId, null);
            log.info("任务 {} 由事件 {} 自动触发，执行轮次 {}{}", task.getId(), trigger.getEventKey(), runId,
                    scopeProjectIds == null ? "（全量）" : "（增量 " + scopeProjectIds.size() + " 个项目）");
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

    private Long enqueue(BizTask task, ProjectDataReadyEvent event, int delay,
                         List<Long> incrementalProjectIds) {
        BizTaskTrigger trigger = new BizTaskTrigger();
        trigger.setTaskId(task.getId());
        trigger.setTriggerEvent(event.eventType());
        trigger.setEventKey(event.eventKey());
        trigger.setEventBatch(truncate(event.eventBatch(), 64));
        trigger.setProjectIds(serializeProjectIds(incrementalProjectIds));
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

    private String serializeProjectIds(List<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(projectIds);
        } catch (Exception e) {
            throw new BizException("触发项目范围序列化失败：" + e.getMessage());
        }
    }

    /** 空字段表示历史/批次/材料事件的全量触发；非空数组表示事件增量范围。 */
    private List<Long> parseProjectIds(String projectIdsJson) {
        if (projectIdsJson == null || projectIdsJson.isBlank()) {
            return null;
        }
        try {
            List<Long> ids = objectMapper.readValue(projectIdsJson, new TypeReference<List<Long>>() {
            });
            return ids == null ? List.of() : ids.stream()
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
        } catch (Exception e) {
            throw new BizException("project_ids 不是合法的项目 ID 数组");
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
                BizTaskTrigger.EVENT_PROJECT_NEW);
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

    /**
     * 最小项目数约束：任务配置了 min 时，本次被任务范围覆盖/归集的项目数不足则不触发。
     * 批次级事件没有具体项目清单时，回退使用事件携带的成功项目总数。
     */
    private boolean enoughProjects(BizTask task, ProjectDataReadyEvent event, int matchedProjectCount) {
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
        int availableCount = matchedProjectCount > 0 ? matchedProjectCount : event.successCount();
        if (availableCount < threshold) {
            log.info("任务 {} 配置最小项目数 {}，本次范围匹配 {} 个（事件就绪 {} 个），暂不触发",
                    task.getId(), threshold, matchedProjectCount, event.successCount());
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
        return truncate(message, 500);
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }
}
