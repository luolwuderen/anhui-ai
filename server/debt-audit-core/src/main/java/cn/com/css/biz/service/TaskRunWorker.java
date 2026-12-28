package cn.com.css.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRun;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.mapper.BizIndicatorValueMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskRunMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 任务执行器：按项目逐条推进「解析 → 指标提取 → 规则校验 → AI 审核」四个节点，
 * 依据资料完整度给出审核结论，并把进度实时写回数据库，供工作台轮询。
 * 指标提取节点在模型通道已接入时走真实 LLM 提取（按材料分组合并）并落库，
 * 未接入或提取异常时跳过，不影响主流程结论。
 */
@Component
@RequiredArgsConstructor
public class TaskRunWorker {

    private static final Logger log = LoggerFactory.getLogger(TaskRunWorker.class);
    private static final int[] PROGRESS_STEPS = {25, 50, 75};
    private static final long STEP_MILLIS = 350L;

    private final BizTaskRunMapper runMapper;
    private final BizTaskRunProjectMapper runProjectMapper;
    private final BizTaskMapper taskMapper;
    private final BizProjectMapper projectMapper;
    private final BizIndicatorMapper indicatorMapper;
    private final BizIndicatorValueMapper valueMapper;
    private final IndicatorExtractService extractService;
    private final ReviewItemFactory reviewItemFactory;
    private final ReportService reportService;

    @Async("taskRunExecutor")
    public void run(Long runId) {
        BizTaskRun run = runMapper.selectById(runId);
        if (run == null) {
            return;
        }
        List<BizTaskRunProject> rows = runProjectMapper.selectByRunId(runId);
        List<Long> projectIds = rows.stream().map(BizTaskRunProject::getProjectId).toList();
        Map<Long, BizProject> projects = projectMapper
                .selectList(new LambdaQueryWrapper<BizProject>().in(BizProject::getId, projectIds))
                .stream()
                .collect(Collectors.toMap(BizProject::getId, Function.identity()));

        for (BizTaskRunProject row : rows) {
            if (interrupted(runId)) {
                return;
            }
            row.setStatus(BizTaskRunProject.STATUS_RUNNING);
            row.setStartTime(LocalDateTime.now());
            runProjectMapper.updateById(row);

            for (int progress : PROGRESS_STEPS) {
                if (!sleepOrContinue()) {
                    return;
                }
                if (interrupted(runId)) {
                    return;
                }
                row.setProgress(progress);
                runProjectMapper.updateById(row);
            }
            if (!sleepOrContinue() || interrupted(runId)) {
                return;
            }

            BizProject project = projects.get(row.getProjectId());
            extractIndicators(run, project);
            row.setStatus(decide(project == null ? null : project.getMaterialCompleteness()));
            row.setProgress(100);
            row.setEndTime(LocalDateTime.now());
            reviewItemFactory.createFor(row);
            runProjectMapper.updateById(row);
        }
        complete(run);
    }

    /**
     * 指标提取节点（T05-07/08/09/10）：仅在模型通道已接入时执行真实提取，
     * 按材料分组合并调用以降低消耗，结果落库 biz_indicator_value；任何异常都只记日志不中断主流程。
     */
    private void extractIndicators(BizTaskRun run, BizProject project) {
        if (project == null || !extractService.isModelConfigured()) {
            return;
        }
        try {
            List<BizIndicator> indicators = indicatorMapper.selectList(new LambdaQueryWrapper<BizIndicator>()
                    .eq(BizIndicator::getLevel, 2)
                    .eq(BizIndicator::getStatus, BizIndicator.STATUS_ENABLED)
                    .eq(BizIndicator::getExtractMode, BizIndicator.MODE_LLM));
            if (indicators.isEmpty()) {
                return;
            }
            // 幂等：重跑时先清理本轮该项目已落库的指标值
            valueMapper.delete(new LambdaQueryWrapper<BizIndicatorValue>()
                    .eq(BizIndicatorValue::getRunId, run.getId())
                    .eq(BizIndicatorValue::getProjectId, project.getId()));
            Map<String, List<BizIndicator>> byDoc = indicators.stream()
                    .collect(Collectors.groupingBy(
                            i -> hasText(i.getDocName()) ? i.getDocName() : "未分类材料",
                            LinkedHashMap::new, Collectors.toList()));
            for (Map.Entry<String, List<BizIndicator>> entry : byDoc.entrySet()) {
                IndicatorExtractService.Context knowledgeContext = extractService.retrieveContext(
                        project.getProjectName(), entry.getKey(), project.getId());
                String context = knowledgeContext.text();
                if (knowledgeContext.hitCount() == 0) {
                    log.info("项目 {} 材料「{}」未取得项目库上下文：scope={}, libId={}, reason={}",
                            project.getId(), entry.getKey(), knowledgeContext.scope(),
                            knowledgeContext.libId(), knowledgeContext.message());
                }
                Map<Long, IndicatorExtractService.Result> results =
                        extractService.extractMany(entry.getValue(), context, project.getId());
                for (BizIndicator ind : entry.getValue()) {
                    IndicatorExtractService.Result r = results.get(ind.getId());
                    if (r == null) {
                        r = extractService.missing(ind, "模型未返回该指标结果");
                    }
                    persistValue(run, project, ind, r);
                }
            }
        } catch (Exception e) {
            log.warn("项目 {} 指标提取失败，已跳过不影响执行：{}", project.getId(), e.getMessage());
        }
    }

    private void persistValue(BizTaskRun run, BizProject project, BizIndicator indicator,
                              IndicatorExtractService.Result r) {
        BizIndicatorValue value = new BizIndicatorValue();
        value.setRunId(run.getId());
        value.setProjectId(project.getId());
        value.setProjectCode(project.getProjectCode());
        value.setProjectName(project.getProjectName());
        value.setIndicatorId(indicator.getId());
        value.setIndicatorCode(indicator.getCode());
        value.setIndicatorName(indicator.getName());
        value.setRoundNo(run.getRoundNo());
        value.setValueText(r.getValue());
        value.setUnit(r.getUnit());
        value.setSourceDoc(r.getSourceDoc());
        value.setSourcePage(r.getSourcePage());
        value.setSourceFragment(r.getSourceFragment());
        value.setConfidence(r.getConfidence());
        value.setMissingReason(r.getMissingReason());
        value.setCorrected(0);
        value.setCreateTime(LocalDateTime.now());
        value.setUpdateTime(LocalDateTime.now());
        valueMapper.insert(value);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /**
     * 资料完整度判定：80% 及以上建议通过，50% 及以上依据不足，其余建议不通过。
     */
    public static String decide(Integer materialCompleteness) {
        int value = materialCompleteness == null ? 0 : materialCompleteness;
        if (value >= 80) {
            return BizTaskRunProject.STATUS_PASS;
        }
        if (value >= 50) {
            return BizTaskRunProject.STATUS_INSUFFICIENT;
        }
        return BizTaskRunProject.STATUS_FAIL;
    }

    private void complete(BizTaskRun run) {
        List<BizTaskRunProject> rows = runProjectMapper.selectByRunId(run.getId());

        // 先为每个项目生成报告初稿，再标记执行完成，避免工作台在报告尚未落库时进入复核
        for (BizTaskRunProject row : rows) {
            if (BizTaskRunProject.STATUS_PASS.equals(row.getStatus())
                    || BizTaskRunProject.STATUS_FAIL.equals(row.getStatus())
                    || BizTaskRunProject.STATUS_INSUFFICIENT.equals(row.getStatus())) {
                reportService.generateDraft(row.getId());
            }
        }

        BizTaskRun update = new BizTaskRun();
        update.setId(run.getId());
        update.setStatus(BizTaskRun.STATUS_COMPLETED);
        update.setTotalCount(rows.size());
        update.setPassCount(count(rows, BizTaskRunProject.STATUS_PASS));
        update.setFailCount(count(rows, BizTaskRunProject.STATUS_FAIL));
        update.setInsufficientCount(count(rows, BizTaskRunProject.STATUS_INSUFFICIENT));
        update.setEndTime(LocalDateTime.now());
        runMapper.updateById(update);

        BizTask task = new BizTask();
        task.setId(run.getTaskId());
        task.setExecStatus("COMPLETED");
        task.setExecRound("第" + run.getRoundNo() + "轮（已完成）");
        task.setUpdateTime(LocalDateTime.now());
        taskMapper.updateById(task);
    }

    private int count(List<BizTaskRunProject> rows, String status) {
        return (int) rows.stream().filter(row -> status.equals(row.getStatus())).count();
    }

    private boolean interrupted(Long runId) {
        BizTaskRun run = runMapper.selectById(runId);
        return run == null || BizTaskRun.STATUS_INTERRUPTED.equals(run.getStatus());
    }

    private boolean sleepOrContinue() {
        try {
            Thread.sleep(STEP_MILLIS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
