package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.ExecRecordVO;
import cn.com.css.biz.dto.ExecTaskVO;
import cn.com.css.biz.dto.ExecWorkbenchVO;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRun;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.TaskRunService;
import cn.com.css.biz.service.TaskRunWorker;
import cn.com.css.biz.service.TaskService;
import cn.com.css.biz.service.TaskWorkflowGateway;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class TaskRunServiceImpl implements TaskRunService {

    private static final Logger log = LoggerFactory.getLogger(TaskRunService.class);
    private static final ObjectMapper CONFIG_MAPPER = new ObjectMapper();

    private final TaskService taskService;
    private final BizTaskMapper taskMapper;
    private final BizProjectMapper projectMapper;
    private final BizTaskProjectMapper taskProjectMapper;
    private final BizTaskRunMapper runMapper;
    private final BizTaskRunProjectMapper runProjectMapper;
    private final TaskRunWorker worker;
    private final ObjectProvider<TaskWorkflowGateway> workflowGateway;

    @Override
    public PageResult<ExecTaskVO> page(PageQuery query, String keyword, String publishStatus, String execStatus) {
        Page<ExecTaskVO> page = new Page<>(query.safePageNum(), query.safePageSize());
        IPage<ExecTaskVO> result = taskMapper.selectExecPage(page, keyword, publishStatus, execStatus);
        result.getRecords().forEach(this::enrichExecRow);
        return PageResult.of(result.getTotal(), result.getRecords());
    }

    @Override
    public ExecWorkbenchVO workbench(Long taskId) {
        BizTask task = taskService.requireAccessible(taskId);
        BizTaskRun latest = runMapper.selectLatest(taskId);
        ExecWorkbenchVO vo = new ExecWorkbenchVO();
        vo.setTaskId(task.getId());
        vo.setName(task.getName());
        vo.setBatch(task.getBatch());
        vo.setExecMode(task.getExecMode());
        vo.setPublishStatus(task.getPublishStatus());
        vo.setExecStatus(task.getExecStatus());
        vo.setExecRound(task.getExecRound());
        vo.setProjectCount(task.getProjectCount());
        vo.setRoundNo(latest == null ? null : latest.getRoundNo());
        vo.setRunId(latest == null ? null : latest.getId());
        vo.setRunStatus(latest == null ? null : latest.getStatus());
        vo.setEngine(latest == null ? null : latest.getEngine());
        vo.setWorkflowRunId(latest == null ? null : latest.getWorkflowRunId());
        vo.setErrorMessage(latest == null ? null : latest.getErrorMessage());
        vo.setRows(projectMapper.selectRunProjects(taskId));
        return vo;
    }

    @Override
    public Long execute(Long taskId) {
        BizTask task = taskService.requireAccessible(taskId);
        List<Long> projectIds = taskProjectMapper.selectProjectIds(taskId);
        return start(task, projectIds, projectIds.size(), BizTaskRun.SCOPE_FULL);
    }

    @Override
    public Long executeScheduled(Long taskId) {
        BizTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new BizException("任务不存在");
        }
        List<Long> projectIds = taskProjectMapper.selectProjectIds(taskId);
        return start(task, projectIds, projectIds.size(), BizTaskRun.SCOPE_FULL);
    }

    @Override
    public Long executeProjectsScheduled(Long taskId, List<Long> requestedProjectIds) {
        BizTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new BizException("任务不存在");
        }
        List<Long> boundProjectIds = taskProjectMapper.selectProjectIds(taskId);
        Set<Long> boundSet = new LinkedHashSet<>(boundProjectIds);
        List<Long> projectIds = requestedProjectIds == null ? List.of() : requestedProjectIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .filter(boundSet::contains)
                .toList();
        if (projectIds.isEmpty()) {
            throw new BizException("本次事件新增项目已不在任务清单中，无需执行");
        }
        return start(task, projectIds, boundProjectIds.size(), BizTaskRun.SCOPE_INCREMENTAL);
    }

    private Long start(BizTask task, List<Long> projectIds, int taskProjectCount, String execScope) {
        Long taskId = task.getId();
        if (!BizTask.STATUS_PUBLISHED.equals(task.getPublishStatus())) {
            throw new BizException("仅已发布任务可执行");
        }
        BizTaskRun latest = runMapper.selectLatest(taskId);
        if (latest != null && BizTaskRun.STATUS_RUNNING.equals(latest.getStatus())) {
            throw new BizException("任务正在执行中，请先终止后再执行");
        }
        if (projectIds == null || projectIds.isEmpty()) {
            throw new BizException("任务未配置项目，无法执行");
        }

        int roundNo = runMapper.selectMaxRound(taskId) + 1;
        BizTaskRun run = new BizTaskRun();
        run.setTaskId(taskId);
        run.setRoundNo(roundNo);
        run.setStatus(BizTaskRun.STATUS_RUNNING);
        run.setEngine(task.getWorkflowId() == null ? BizTaskRun.ENGINE_BUILTIN : BizTaskRun.ENGINE_WORKFLOW);
        run.setExecScope(execScope);
        run.setTotalCount(projectIds.size());
        run.setPassCount(0);
        run.setFailCount(0);
        run.setInsufficientCount(0);
        run.setStartTime(LocalDateTime.now());
        run.setCreateTime(LocalDateTime.now());
        runMapper.insert(run);

        List<BizTaskRunProject> rows = new ArrayList<>();
        for (Long projectId : projectIds) {
            BizTaskRunProject row = new BizTaskRunProject();
            row.setRunId(run.getId());
            row.setTaskId(taskId);
            row.setProjectId(projectId);
            row.setStatus(BizTaskRunProject.STATUS_PENDING);
            row.setProgress(0);
            row.setReviewStatus(BizTaskRunProject.REVIEW_PENDING);
            runProjectMapper.insert(row);
            rows.add(row);
        }

        BizTask update = new BizTask();
        update.setId(taskId);
        update.setExecStatus("RUNNING");
        update.setExecRound("第" + roundNo + "轮（执行中）");
        update.setProjectCount(taskProjectCount);
        update.setUpdateTime(LocalDateTime.now());
        taskMapper.updateById(update);

        if (task.getWorkflowId() != null) {
            submitWorkflow(task, run, rows);
        } else {
            worker.run(run.getId());
        }
        return run.getId();
    }

    /**
     * 绑定工作流时按项目逐个提交：一个项目一次流程运行，入参带 projectId，
     * 终态由编排模块按项目回写结论（见 TaskRunWorkflowListener）；
     * 任一项目提交失败即取消本轮已提交的运行并把轮次置为中断，避免半途产生无主结果。
     */
    private void submitWorkflow(BizTask task, BizTaskRun run, List<BizTaskRunProject> rows) {
        TaskWorkflowGateway gateway = workflowGateway.getIfAvailable();
        if (gateway == null) {
            throw failRun(task, run, "工作流执行器未装配，无法按绑定流程执行");
        }
        String reason = gateway.checkRunnable(task.getWorkflowId());
        if (reason != null) {
            throw failRun(task, run, reason);
        }
        List<Long> submitted = new ArrayList<>();
        for (BizTaskRunProject row : rows) {
            Map<String, Object> input = new LinkedHashMap<>();
            input.put("taskId", task.getId());
            input.put("taskName", task.getName());
            input.put("batch", task.getBatch());
            input.put("roundNo", run.getRoundNo());
            input.put("taskRunId", run.getId());
            input.put("projectId", row.getProjectId());
            input.put("projectIds", List.of(row.getProjectId()));
            // 先置运行中，避免异步工作流极快结束时终态回写被提交后的 RUNNING 更新覆盖。
            BizTaskRunProject starting = new BizTaskRunProject();
            starting.setId(row.getId());
            starting.setStatus(BizTaskRunProject.STATUS_RUNNING);
            starting.setStartTime(LocalDateTime.now());
            runProjectMapper.updateById(starting);
            try {
                Long workflowRunId = gateway.submit(task.getWorkflowId(), input,
                        TaskWorkflowGateway.BIZ_TYPE_TASK_RUN_PROJECT, row.getId());
                submitted.add(workflowRunId);
                // 只回写运行 ID，不覆盖监听器可能已经写入的终态、审核项统计和风险等级。
                BizTaskRunProject runIdUpdate = new BizTaskRunProject();
                runIdUpdate.setId(row.getId());
                runIdUpdate.setWorkflowRunId(workflowRunId);
                runProjectMapper.updateById(runIdUpdate);
            } catch (RuntimeException e) {
                String message = e.getMessage() == null || e.getMessage().isBlank()
                        ? "流程提交失败" : e.getMessage();
                cancelSubmitted(gateway, submitted);
                markRowError(row, message);
                throw failRun(task, run, message);
            }
        }
    }

    private void cancelSubmitted(TaskWorkflowGateway gateway, List<Long> workflowRunIds) {
        for (Long workflowRunId : workflowRunIds) {
            try {
                gateway.cancel(workflowRunId);
            } catch (RuntimeException e) {
                log.warn("取消流程运行 {} 失败：{}", workflowRunId, e.getMessage());
            }
        }
    }

    /** 项目提交失败：明细保留待执行状态并写失败原因，不伪造审核结论。 */
    private void markRowError(BizTaskRunProject row, String message) {
        BizTaskRunProject update = new BizTaskRunProject();
        update.setId(row.getId());
        update.setStatus(BizTaskRunProject.STATUS_PENDING);
        update.setErrorMessage(truncate(message));
        runProjectMapper.updateById(update);
    }

    /** 提交失败时如实落库：轮次置为中断并写明原因，任务回到中断态可再次发起。 */
    private BizException failRun(BizTask task, BizTaskRun run, String message) {
        log.warn("任务 {} 第 {} 轮提交工作流失败：{}", task.getId(), run.getRoundNo(), message);
        BizTaskRun update = new BizTaskRun();
        update.setId(run.getId());
        update.setStatus(BizTaskRun.STATUS_INTERRUPTED);
        update.setErrorMessage(truncate(message));
        update.setEndTime(LocalDateTime.now());
        runMapper.updateById(update);

        BizTask taskUpdate = new BizTask();
        taskUpdate.setId(task.getId());
        taskUpdate.setExecStatus("INTERRUPTED");
        taskUpdate.setExecRound("第" + run.getRoundNo() + "轮（提交失败）");
        taskUpdate.setUpdateTime(LocalDateTime.now());
        taskMapper.updateById(taskUpdate);
        return new BizException(message);
    }

    private String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }

    @Override
    public void stop(Long runId) {
        BizTaskRun run = runMapper.selectById(runId);
        if (run == null) {
            throw new BizException("执行轮次不存在");
        }
        taskService.requireAccessible(run.getTaskId());
        if (!BizTaskRun.STATUS_RUNNING.equals(run.getStatus())) {
            throw new BizException("该轮次已结束，无需终止");
        }
        List<BizTaskRunProject> rows = runProjectMapper.selectByRunId(runId);

        BizTaskRun update = new BizTaskRun();
        update.setStatus(BizTaskRun.STATUS_INTERRUPTED);
        update.setTotalCount(rows.size());
        update.setPassCount((int) count(rows, BizTaskRunProject.STATUS_PASS));
        update.setFailCount((int) count(rows, BizTaskRunProject.STATUS_FAIL));
        update.setInsufficientCount((int) count(rows, BizTaskRunProject.STATUS_INSUFFICIENT));
        update.setEndTime(LocalDateTime.now());
        int changed = runMapper.update(update, new LambdaUpdateWrapper<BizTaskRun>()
                .eq(BizTaskRun::getId, runId)
                .eq(BizTaskRun::getStatus, BizTaskRun.STATUS_RUNNING));
        if (changed == 0) {
            throw new BizException("该轮次已结束，无需终止");
        }
        runProjectMapper.resetRunning(runId);

        BizTask task = new BizTask();
        task.setId(run.getTaskId());
        task.setExecStatus("INTERRUPTED");
        task.setExecRound("第" + run.getRoundNo() + "轮（已中断）");
        task.setUpdateTime(LocalDateTime.now());
        taskMapper.updateById(task);

        // 工作流引擎：逐个中断在途的流程运行，避免后台线程继续跑完并回写结果
        boolean workflowBound = rows.stream().anyMatch(row -> row.getWorkflowRunId() != null);
        if (workflowBound) {
            TaskWorkflowGateway gateway = workflowGateway.getIfAvailable();
            if (gateway == null) {
                log.warn("工作流执行器未装配，轮次 {} 的在途流程运行无法中断", runId);
            } else {
                for (BizTaskRunProject row : rows) {
                    if (row.getWorkflowRunId() == null) {
                        continue;
                    }
                    try {
                        gateway.cancel(row.getWorkflowRunId());
                    } catch (RuntimeException e) {
                        log.warn("中断流程运行 {} 失败：{}", row.getWorkflowRunId(), e.getMessage());
                    }
                }
            }
        }
    }

    @Override
    public List<ExecRecordVO> records(Long taskId) {
        taskService.requireAccessible(taskId);
        List<ExecRecordVO> list = new ArrayList<>();
        for (BizTaskRun run : runMapper.selectByTask(taskId)) {
            ExecRecordVO vo = new ExecRecordVO();
            vo.setRunId(run.getId());
            vo.setRoundNo(run.getRoundNo());
            vo.setStatus(run.getStatus());
            vo.setTotalCount(run.getTotalCount());
            vo.setPassCount(run.getPassCount());
            vo.setFailCount(run.getFailCount());
            vo.setInsufficientCount(run.getInsufficientCount());
            vo.setStartTime(run.getStartTime());
            vo.setEndTime(run.getEndTime());
            vo.setProjects(runProjectMapper.selectRecordProjects(run.getId()));
            list.add(vo);
        }
        return list;
    }

    private void enrichExecRow(ExecTaskVO vo) {
        fillReviewDefaults(vo);
        parseTaskConfig(vo);

        int total = vo.getProjectCount() == null ? 0 : vo.getProjectCount();
        int finished = vo.getResultCount() == null ? 0 : vo.getResultCount();
        vo.setProgress(total <= 0 ? 0 : Math.min(100, (int) Math.round(finished * 100.0 / total)));

        if (vo.getRunId() == null) {
            return;
        }
        BizTaskRun run = runMapper.selectById(vo.getRunId());
        if (run == null) {
            return;
        }
        vo.setStartTime(run.getStartTime());
        vo.setEndTime(run.getEndTime());
        if (run.getStartTime() != null && run.getEndTime() != null) {
            vo.setDurationSeconds(Duration.between(run.getStartTime(), run.getEndTime()).getSeconds());
        }
        if (BizTaskRun.STATUS_COMPLETED.equals(run.getStatus())) {
            vo.setProgress(100);
        } else if (run.getTotalCount() != null && run.getTotalCount() > 0) {
            vo.setProgress(Math.min(100,
                    (int) Math.round(finished * 100.0 / run.getTotalCount())));
        }
    }

    private void parseTaskConfig(ExecTaskVO vo) {
        String configJson = vo.getConfigJson();
        if (configJson == null || configJson.isBlank()) {
            return;
        }
        try {
            JsonNode config = CONFIG_MAPPER.readTree(configJson);
            JsonNode region = config.path("scope").path("region");
            if (!region.isMissingNode() && !region.isNull() && !region.asText().isBlank()) {
                vo.setRegion(region.asText().trim());
            }
            JsonNode tier = config.path("auditTier");
            if (!tier.isMissingNode() && !tier.isNull() && !tier.asText().isBlank()) {
                vo.setAuditTier(tier.asText().trim());
            }
        } catch (Exception ignored) {
            // 历史配置可能不是合法 JSON，列表只保留空区划，不影响执行监控。
        }
    }

    private void fillReviewDefaults(ExecTaskVO vo) {
        if (vo.getRoundNo() == null) {
            int count = vo.getProjectCount() == null ? 0 : vo.getProjectCount();
            vo.setPassCount(0);
            vo.setFailCount(0);
            vo.setInsufficientCount(0);
            vo.setResultCount(0);
            vo.setPendingReviewCount(count);
            vo.setDoingReviewCount(0);
            vo.setDoneReviewCount(0);
        }
    }

    private long count(List<BizTaskRunProject> rows, String status) {
        return rows.stream().filter(row -> status.equals(row.getStatus())).count();
    }
}
