package cn.com.css.biz.workflow.trigger;

import cn.com.css.biz.dto.ExecutedRuleResult;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRun;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskRunMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.ReportService;
import cn.com.css.biz.service.ReviewItemFactory;
import cn.com.css.biz.service.TaskWorkflowGateway;
import cn.com.css.biz.workflow.ProjectConclusion;
import cn.com.css.biz.workflow.engine.WorkflowRunResult;
import cn.com.css.common.tenant.TenantContext;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 工作流终态回写任务执行：任务按项目逐个提交流程运行（bizType=TASK_RUN_PROJECT），
 * 每个运行结束后把项目结论写回执行明细；同一轮次全部项目都有结果后汇总轮次与任务状态。
 *
 * <p>结论口径见 {@link ProjectConclusion}：节点输出 {@code projects[].status} 优先，
 * 其次风险等级映射；流程未给出结论或执行失败时只写失败原因，明细状态保持待执行，不伪造结论。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TaskRunWorkflowListener {

    private final BizTaskRunMapper runMapper;
    private final BizTaskRunProjectMapper runProjectMapper;
    private final BizTaskMapper taskMapper;
    private final ReviewItemFactory reviewItemFactory;
    private final ReportService reportService;
    /** 报告初稿并发冲突重试次数 */
    private static final int DRAFT_MAX_ATTEMPTS = 3;

    @EventListener
    public void onFinished(WorkflowRunFinishedEvent event) {
        if (!TaskWorkflowGateway.BIZ_TYPE_TASK_RUN_PROJECT.equals(event.bizType()) || event.bizId() == null) {
            return;
        }
        TenantContext.platform(() -> applyProjectRun(event));
    }

    private void applyProjectRun(WorkflowRunFinishedEvent event) {
        BizTaskRunProject row = runProjectMapper.selectById(event.bizId());
        if (row == null) {
            log.warn("工作流 {} 回写的任务执行明细 {} 不存在", event.runId(), event.bizId());
            return;
        }
        if (isConclusion(row.getStatus())) {
            log.info("任务执行明细 {} 已有结论 {}，忽略流程 {} 的回写", row.getId(), row.getStatus(), event.runId());
            return;
        }
        BizTaskRun run = runMapper.selectById(row.getRunId());
        if (run == null || !BizTaskRun.STATUS_RUNNING.equals(run.getStatus())) {
            log.info("任务执行轮次 {} 已结束，忽略流程 {} 的项目回写", row.getRunId(), event.runId());
            return;
        }

        String status = null;
        String error = null;
        if (WorkflowRunResult.SUCCESS.equals(event.status()) || WorkflowRunResult.PARTIAL.equals(event.status())) {
            status = ProjectConclusion.fromOutput(event.output());
            if (status == null) {
                error = "流程未输出项目结论";
            }
        } else {
            error = errorOf(event);
        }

        BizTaskRunProject update = new BizTaskRunProject();
        update.setId(row.getId());
        update.setProgress(100);
        update.setEndTime(LocalDateTime.now());
        if (status != null) {
            update.setStatus(status);
        }
        if (error != null) {
            update.setErrorMessage(truncate(error));
        }
        runProjectMapper.updateById(update);

        if (status != null) {
            row.setStatus(status);
            row.setProgress(100);
            row.setEndTime(update.getEndTime());
            List<ExecutedRuleResult> executedRules =
                    WorkflowRuleOutputExtractor.extract(event.output(), row.getProjectId());
            reviewItemFactory.createFor(row, executedRules);
            // 规则审核项只反映单条规则风险；流程聚合出的风险（含指标缺失等）是项目级口径，
            // 存在合法 riskLevel 时以流程输出为准，避免“依据不足结论 + 低风险”不一致。
            String workflowRisk = ProjectConclusion.normalizeRisk(event.output().get("riskLevel"));
            if ("MEDIUM".equals(workflowRisk)) {
                workflowRisk = BizTaskRunProject.RISK_MID;
            }
            if (workflowRisk != null) {
                row.setRiskLevel(workflowRisk);
            }
            // ReviewItemFactory 仅回写内存对象；生成初稿会按 ID 重新读库，需先持久化审核项统计与风险等级。
            BizTaskRunProject reviewStats = new BizTaskRunProject();
            reviewStats.setId(row.getId());
            reviewStats.setItemTotal(row.getItemTotal());
            reviewStats.setConfirmedCount(row.getConfirmedCount());
            reviewStats.setRiskLevel(row.getRiskLevel());
            runProjectMapper.updateById(reviewStats);
            generateDraft(row);
        }
        finalizeRound(run);
    }

    /** 同一轮次项目全部有结果（结论或失败原因）后汇总轮次与任务状态，仅允许一个线程落终态。 */
    private void finalizeRound(BizTaskRun run) {
        List<BizTaskRunProject> rows = runProjectMapper.selectByRunId(run.getId());
        boolean pending = rows.stream()
                .anyMatch(row -> !isConclusion(row.getStatus()) && isBlank(row.getErrorMessage()));
        if (pending) {
            return;
        }
        long missing = rows.stream().filter(row -> !isConclusion(row.getStatus())).count();
        boolean allMissing = !rows.isEmpty() && missing == rows.size();

        BizTaskRun update = new BizTaskRun();
        update.setStatus(allMissing ? BizTaskRun.STATUS_INTERRUPTED : BizTaskRun.STATUS_COMPLETED);
        update.setTotalCount(rows.size());
        update.setPassCount(count(rows, BizTaskRunProject.STATUS_PASS));
        update.setFailCount(count(rows, BizTaskRunProject.STATUS_FAIL));
        update.setInsufficientCount(count(rows, BizTaskRunProject.STATUS_INSUFFICIENT));
        update.setErrorMessage(missing == 0 ? null : missing + " 个项目未产出结论：" + firstError(rows));
        update.setEndTime(LocalDateTime.now());
        int changed = runMapper.update(update, new LambdaUpdateWrapper<BizTaskRun>()
                .eq(BizTaskRun::getId, run.getId())
                .eq(BizTaskRun::getStatus, BizTaskRun.STATUS_RUNNING));
        if (changed == 0) {
            return;
        }

        BizTask task = new BizTask();
        task.setId(run.getTaskId());
        task.setExecStatus(allMissing ? "INTERRUPTED" : "COMPLETED");
        task.setExecRound("第" + run.getRoundNo() + "轮（" + (allMissing ? "执行失败" : "已完成") + "）");
        task.setUpdateTime(LocalDateTime.now());
        taskMapper.updateById(task);
    }

    /**
     * 生成报告初稿：多个项目的流程运行会并行结束，初稿写入报告明细时可能遇到数据库死锁，
     * 遇到并发冲突按 150ms 递增退避重试，仍失败则告警但不阻断结论回写。
     */
    private void generateDraft(BizTaskRunProject row) {
        for (int attempt = 1; attempt <= DRAFT_MAX_ATTEMPTS; attempt++) {
            try {
                reportService.generateDraft(row.getId());
                return;
            } catch (ConcurrencyFailureException e) {
                if (attempt == DRAFT_MAX_ATTEMPTS) {
                    log.warn("项目 {} 报告初稿生成失败：{}", row.getProjectId(), e.toString(), e);
                    return;
                }
                log.info("项目 {} 报告初稿生成遇到并发冲突，第 {} 次重试", row.getProjectId(), attempt);
                if (!pause(150L * attempt)) {
                    return;
                }
            } catch (RuntimeException e) {
                log.warn("项目 {} 报告初稿生成失败：{}", row.getProjectId(), e.toString(), e);
                return;
            }
        }
    }

    private boolean pause(long millis) {
        try {
            Thread.sleep(millis);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private String errorOf(WorkflowRunFinishedEvent event) {
        if (event.error() != null && !event.error().isBlank()) {
            return event.error();
        }
        if (WorkflowRunResult.CANCELLED.equals(event.status())) {
            return "流程执行已取消";
        }
        return "流程执行" + event.status();
    }

    private String firstError(List<BizTaskRunProject> rows) {
        return rows.stream()
                .map(row -> row.getErrorMessage() == null ? "" : row.getErrorMessage())
                .filter(text -> !text.isBlank())
                .findFirst()
                .orElse("");
    }

    private boolean isConclusion(String status) {
        return BizTaskRunProject.STATUS_PASS.equals(status)
                || BizTaskRunProject.STATUS_FAIL.equals(status)
                || BizTaskRunProject.STATUS_INSUFFICIENT.equals(status);
    }

    private boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private int count(List<BizTaskRunProject> rows, String status) {
        return (int) rows.stream().filter(row -> status.equals(row.getStatus())).count();
    }

    private String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }
}
