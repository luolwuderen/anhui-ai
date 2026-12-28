package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.PilotBatchVO;
import cn.com.css.biz.dto.PilotDetailVO;
import cn.com.css.biz.dto.PilotProjectVO;
import cn.com.css.biz.dto.PilotStatsVO;
import cn.com.css.biz.dto.PilotTaskOptionVO;
import cn.com.css.biz.dto.QualitySampleStatsVO;
import cn.com.css.biz.dto.QualitySampleVO;
import cn.com.css.biz.dto.SavePilotBatchRequest;
import cn.com.css.biz.dto.TaskVO;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizPilotBatch;
import cn.com.css.biz.entity.BizPilotProject;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizReportTemplate;
import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRun;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.mapper.BizPilotBatchMapper;
import cn.com.css.biz.mapper.BizPilotProjectMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizQualitySampleMapper;
import cn.com.css.biz.mapper.BizReportTemplateMapper;
import cn.com.css.biz.mapper.BizRuleMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.PilotReportRenderer;
import cn.com.css.biz.service.PilotService;
import cn.com.css.biz.service.TaskRunService;
import cn.com.css.biz.service.TaskService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PilotServiceImpl implements PilotService {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");

    private final BizPilotBatchMapper batchMapper;
    private final BizPilotProjectMapper pilotProjectMapper;
    private final BizQualitySampleMapper sampleMapper;
    private final BizTaskProjectMapper taskProjectMapper;
    private final BizProjectMapper projectMapper;
    private final BizTaskRunMapper runMapper;
    private final BizTaskRunProjectMapper runProjectMapper;
    private final BizReportTemplateMapper templateMapper;
    private final BizRuleMapper ruleMapper;
    private final BizIndicatorMapper indicatorMapper;
    private final TaskService taskService;
    private final TaskRunService taskRunService;
    private final ObjectMapper objectMapper;

    @Override
    public PageResult<PilotBatchVO> page(PageQuery query, String keyword, String status) {
        Page<PilotBatchVO> page = new Page<>(query.safePageNum(), query.safePageSize());
        IPage<PilotBatchVO> rows = batchMapper.selectPilotPage(page, keyword, status);
        rows.getRecords().stream()
                .filter(row -> BizPilotBatch.STATUS_RUNNING.equals(row.getStatus()))
                .forEach(row -> syncByBatchId(row.getId()));
        return PageResult.of(rows.getTotal(), rows.getRecords());
    }

    @Override
    public PilotStatsVO stats() {
        PilotStatsVO stats = batchMapper.selectPilotStats();
        return stats == null ? new PilotStatsVO() : stats;
    }

    @Override
    public List<PilotTaskOptionVO> taskOptions() {
        PageQuery query = new PageQuery();
        query.setPageSize(200);
        List<TaskVO> tasks = taskService.page(query, null, BizTask.STATUS_PUBLISHED).getRecords();
        List<PilotTaskOptionVO> options = new ArrayList<>();
        for (TaskVO task : tasks) {
            PilotTaskOptionVO option = new PilotTaskOptionVO();
            option.setTaskId(task.getId());
            option.setTaskName(task.getName());
            option.setBatch(task.getBatch());
            List<Long> projectIds = taskProjectMapper.selectProjectIds(task.getId());
            option.setProjectCount(projectIds.size());
            if (!projectIds.isEmpty()) {
                List<BizProject> projects = projectMapper.selectBatchIds(projectIds);
                projects.stream().sorted((a, b) -> Long.compare(a.getId(), b.getId())).forEach(project -> {
                    PilotTaskOptionVO.ProjectOption row = new PilotTaskOptionVO.ProjectOption();
                    row.setId(project.getId());
                    row.setProjectCode(project.getProjectCode());
                    row.setProjectName(project.getProjectName());
                    row.setUnit(project.getUnit());
                    row.setProjectType(project.getProjectType());
                    row.setApplyAmount(project.getApplyAmount());
                    row.setMaterialCompleteness(project.getMaterialCompleteness());
                    option.getProjects().add(row);
                });
            }
            options.add(option);
        }
        return options;
    }

    @Transactional
    @Override
    public Long create(SavePilotBatchRequest request) {
        BizTask task = taskService.requireAccessible(request.getTaskId());
        if (!BizTask.STATUS_PUBLISHED.equals(task.getPublishStatus())) {
            throw new BizException("仅已发布任务可创建试点批次");
        }
        List<Long> taskProjectIds = taskProjectMapper.selectProjectIds(task.getId());
        if (taskProjectIds.isEmpty()) {
            throw new BizException("所选任务未配置项目，无法创建试点批次");
        }
        List<Long> projectIds = request.getProjectIds() == null ? List.of()
                : request.getProjectIds().stream().filter(Objects::nonNull).distinct().toList();
        if (projectIds.isEmpty()) {
            projectIds = taskProjectIds;
        }
        if (!taskProjectIds.containsAll(projectIds)) {
            throw new BizException("存在不属于所选任务的项目，请重新选择");
        }

        BizPilotBatch batch = new BizPilotBatch();
        batch.setBatchNo(nextBatchNo());
        batch.setName(request.getName().trim());
        batch.setBatchName(blankToNull(request.getBatchName()) == null ? task.getBatch()
                : request.getBatchName().trim());
        batch.setTaskId(task.getId());
        batch.setTaskName(task.getName());
        batch.setStatus(BizPilotBatch.STATUS_DRAFT);
        batch.setProjectCount(projectIds.size());
        batch.setPassCount(0);
        batch.setFailCount(0);
        batch.setInsufficientCount(0);
        batch.setSampleCount(0);
        batch.setConsistentCount(0);
        batch.setOperator(displayName(CurrentUserHolder.get()));
        batch.setRemark(request.getRemark());
        batch.setCreatedBy(CurrentUserHolder.get().getUserId());
        batch.setCreateTime(LocalDateTime.now());
        batch.setUpdateTime(LocalDateTime.now());
        batchMapper.insert(batch);

        List<BizProject> projects = projectMapper.selectBatchIds(projectIds);
        Map<Long, BizProject> byId = projects.stream()
                .collect(Collectors.toMap(BizProject::getId, Function.identity()));
        for (Long projectId : projectIds) {
            BizProject project = byId.get(projectId);
            if (project == null) {
                continue;
            }
            BizPilotProject row = new BizPilotProject();
            row.setBatchId(batch.getId());
            row.setProjectId(project.getId());
            row.setProjectCode(project.getProjectCode());
            row.setProjectName(project.getProjectName());
            row.setUnit(project.getUnit());
            row.setProjectType(project.getProjectType());
            row.setApplyAmount(project.getApplyAmount());
            row.setMaterialCompleteness(project.getMaterialCompleteness());
            row.setStatus(BizPilotProject.STATUS_PENDING);
            row.setCreateTime(LocalDateTime.now());
            row.setUpdateTime(LocalDateTime.now());
            pilotProjectMapper.insert(row);
        }
        return batch.getId();
    }

    @Transactional
    @Override
    public PilotBatchVO start(Long id) {
        BizPilotBatch batch = require(id);
        if (!BizPilotBatch.STATUS_DRAFT.equals(batch.getStatus())) {
            throw new BizException("仅待启动批次可启动试点");
        }
        BizTask task = taskService.requireAccessible(batch.getTaskId());
        if (!BizTask.STATUS_PUBLISHED.equals(task.getPublishStatus())) {
            throw new BizException("关联任务未发布或已停用，请先在任务管理中启用");
        }
        Long runId = taskRunService.execute(task.getId());

        batch.setRunId(runId);
        batch.setStatus(BizPilotBatch.STATUS_RUNNING);
        batch.setStartTime(LocalDateTime.now());
        batch.setOperator(displayName(CurrentUserHolder.get()));
        batch.setUpdateTime(LocalDateTime.now());
        batchMapper.updateById(batch);

        for (BizPilotProject row : pilotProjectMapper.selectRowsByBatch(id)) {
            row.setRunId(runId);
            row.setStatus(BizPilotProject.STATUS_PENDING);
            row.setUpdateTime(LocalDateTime.now());
            pilotProjectMapper.updateById(row);
        }
        return toVO(batchMapper.selectById(id));
    }

    @Override
    public PilotDetailVO detail(Long id) {
        BizPilotBatch batch = require(id);
        syncFromRun(batch);
        batch = batchMapper.selectById(id);
        PilotDetailVO detail = new PilotDetailVO();
        detail.setBatch(toVO(batch));
        detail.setProjects(pilotProjectMapper.selectByBatch(id));
        QualitySampleStatsVO sampleStats = sampleMapper.selectSampleStats(id);
        detail.setSampleStats(sampleStats);
        detail.setSamples(sampleMapper.selectRecent(id, 5));
        return detail;
    }

    @Override
    public String reportFileName(Long id) {
        return require(id).getBatchNo() + "-试点运行报告.doc";
    }

    @Override
    public byte[] report(Long id) {
        BizPilotBatch batch = require(id);
        syncFromRun(batch);
        return PilotReportRenderer.render(toVO(batch), pilotProjectMapper.selectByBatch(id),
                sampleMapper.selectSampleStats(id), sampleMapper.selectRecent(id, 10),
                displayName(CurrentUserHolder.get())).getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public String configFileName(Long id) {
        return require(id).getBatchNo() + "-配置资产.json";
    }

    @Override
    public byte[] configAssets(Long id) {
        BizPilotBatch batch = require(id);
        syncFromRun(batch);
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("exportedAt", LocalDateTime.now().toString());
        root.put("exportedBy", displayName(CurrentUserHolder.get()));
        root.put("batch", toVO(batchMapper.selectById(id)));
        BizTask task = taskService.requireAccessible(batch.getTaskId());
        Map<String, Object> taskMap = new LinkedHashMap<>();
        taskMap.put("id", task.getId());
        taskMap.put("name", task.getName());
        taskMap.put("batch", task.getBatch());
        taskMap.put("execMode", task.getExecMode());
        taskMap.put("configJson", task.getConfigJson());
        root.put("task", taskMap);
        root.put("projects", pilotProjectMapper.selectByBatch(id));
        root.put("qualitySamples", sampleMapper.selectRecent(id, 500));

        root.put("rules", ruleMapper.selectList(new LambdaQueryWrapper<BizRule>()
                        .select(BizRule::getCode, BizRule::getName, BizRule::getAnalysisType,
                                BizRule::getRuleType, BizRule::getVersionNo, BizRule::getIsKey, BizRule::getStatus)
                        .orderByAsc(BizRule::getCode))
                .stream().map(rule -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("code", rule.getCode());
                    map.put("name", rule.getName());
                    map.put("analysisType", rule.getAnalysisType());
                    map.put("ruleType", rule.getRuleType());
                    map.put("versionNo", rule.getVersionNo());
                    map.put("isKey", rule.getIsKey());
                    map.put("status", rule.getStatus());
                    return map;
                }).toList());

        root.put("indicators", indicatorMapper.selectList(new LambdaQueryWrapper<BizIndicator>()
                        .select(BizIndicator::getCode, BizIndicator::getName, BizIndicator::getCategory,
                                BizIndicator::getExtractMode, BizIndicator::getFieldName, BizIndicator::getStatus)
                        .orderByAsc(BizIndicator::getSortNo))
                .stream().map(indicator -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("code", indicator.getCode());
                    map.put("name", indicator.getName());
                    map.put("category", indicator.getCategory());
                    map.put("extractMode", indicator.getExtractMode());
                    map.put("fieldName", indicator.getFieldName());
                    map.put("status", indicator.getStatus());
                    return map;
                }).toList());

        root.put("reportTemplates", templateMapper.selectList(new LambdaQueryWrapper<BizReportTemplate>()
                        .select(BizReportTemplate::getName, BizReportTemplate::getVersion,
                                BizReportTemplate::getStatus)
                        .orderByAsc(BizReportTemplate::getId))
                .stream().map(template -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("name", template.getName());
                    map.put("version", template.getVersion());
                    map.put("status", template.getStatus());
                    return map;
                }).toList());

        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(root);
        } catch (Exception e) {
            throw new BizException("配置资产导出失败");
        }
    }

    @Override
    public BizPilotBatch require(Long id) {
        BizPilotBatch batch = batchMapper.selectById(id);
        if (batch == null) {
            throw new BizException("试点批次不存在");
        }
        taskService.requireAccessible(batch.getTaskId());
        return batch;
    }

    private void syncByBatchId(Long id) {
        BizPilotBatch batch = batchMapper.selectById(id);
        if (batch != null) {
            syncFromRun(batch);
        }
    }

    /**
     * 按执行轮次回填试点项目状态，并重算性能指标与抽检一致率。
     */
    private void syncFromRun(BizPilotBatch batch) {
        if (batch.getRunId() == null) {
            return;
        }
        BizTaskRun run = runMapper.selectById(batch.getRunId());
        if (run == null) {
            return;
        }
        Map<Long, BizTaskRunProject> runRows = runProjectMapper.selectByRunId(batch.getRunId()).stream()
                .collect(Collectors.toMap(BizTaskRunProject::getProjectId, Function.identity(), (a, b) -> a));
        List<BizPilotProject> rows = pilotProjectMapper.selectRowsByBatch(batch.getId());

        int pass = 0;
        int fail = 0;
        int insufficient = 0;
        List<Integer> durations = new ArrayList<>();
        for (BizPilotProject row : rows) {
            BizTaskRunProject runRow = runRows.get(row.getProjectId());
            if (runRow == null) {
                continue;
            }
            Integer duration = seconds(runRow.getStartTime(), runRow.getEndTime());
            boolean changed = !Objects.equals(row.getStatus(), runRow.getStatus())
                    || !Objects.equals(row.getRunProjectId(), runRow.getId())
                    || !Objects.equals(row.getDuration(), duration)
                    || !Objects.equals(row.getItemTotal(), runRow.getItemTotal())
                    || !Objects.equals(row.getReviewStatus(), runRow.getReviewStatus())
                    || !Objects.equals(row.getRiskLevel(), runRow.getRiskLevel())
                    || !Objects.equals(row.getReviewResult(), runRow.getReviewResult());
            row.setStatus(runRow.getStatus());
            row.setRunProjectId(runRow.getId());
            row.setDuration(duration);
            row.setItemTotal(runRow.getItemTotal());
            row.setReviewStatus(runRow.getReviewStatus());
            row.setRiskLevel(runRow.getRiskLevel());
            row.setReviewResult(runRow.getReviewResult());
            row.setStartTime(runRow.getStartTime());
            row.setEndTime(runRow.getEndTime());
            if (changed) {
                row.setUpdateTime(LocalDateTime.now());
                pilotProjectMapper.updateById(row);
            }
            if (BizTaskRunProject.STATUS_PASS.equals(runRow.getStatus())) {
                pass++;
            } else if (BizTaskRunProject.STATUS_FAIL.equals(runRow.getStatus())) {
                fail++;
            } else if (BizTaskRunProject.STATUS_INSUFFICIENT.equals(runRow.getStatus())) {
                insufficient++;
            }
            if (duration != null) {
                durations.add(duration);
            }
        }

        batch.setProjectCount(rows.size());
        batch.setPassCount(pass);
        batch.setFailCount(fail);
        batch.setInsufficientCount(insufficient);
        if (!durations.isEmpty()) {
            Collections.sort(durations);
            BigDecimal avg = BigDecimal.valueOf(durations.stream().mapToInt(Integer::intValue).average().orElse(0))
                    .setScale(1, RoundingMode.HALF_UP);
            batch.setAvgDuration(avg);
            batch.setP95Duration(percentile(durations, 0.95));
            batch.setMaxDuration(durations.get(durations.size() - 1));
        }
        long totalSeconds = seconds(run.getStartTime(), run.getEndTime()) == null
                ? 0 : seconds(run.getStartTime(), run.getEndTime());
        if (totalSeconds > 0 && rows.size() > 0) {
            batch.setThroughput(BigDecimal.valueOf(rows.size() * 3600.0 / totalSeconds)
                    .setScale(2, RoundingMode.HALF_UP));
        }
        if (!BizTaskRun.STATUS_RUNNING.equals(run.getStatus())) {
            batch.setStatus(BizTaskRun.STATUS_INTERRUPTED.equals(run.getStatus())
                    ? BizPilotBatch.STATUS_STOPPED : BizPilotBatch.STATUS_COMPLETED);
            batch.setEndTime(run.getEndTime());
        }
        QualitySampleStatsVO sampleStats = sampleMapper.selectSampleStats(batch.getId());
        batch.setSampleCount(sampleStats.getTotal() == null ? 0 : sampleStats.getTotal());
        batch.setConsistentCount(sampleStats.getConsistent() == null ? 0 : sampleStats.getConsistent());
        batch.setConsistencyRate(sampleStats.getRate());
        batch.setUpdateTime(LocalDateTime.now());
        batchMapper.updateById(batch);
    }

    private Integer seconds(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            return null;
        }
        long value = java.time.Duration.between(start, end).getSeconds();
        return value < 0 ? null : (int) value;
    }

    private Integer percentile(List<Integer> sorted, double ratio) {
        if (sorted.isEmpty()) {
            return null;
        }
        int index = (int) Math.ceil(sorted.size() * ratio) - 1;
        return sorted.get(Math.max(0, Math.min(sorted.size() - 1, index)));
    }

    private String nextBatchNo() {
        String prefix = "PILOT-" + MONTH.format(LocalDate.now()) + "-";
        int seq = batchMapper.countByNoPrefix(prefix) + 1;
        String no = prefix + String.format("%03d", seq);
        while (batchMapper.countByNo(no) > 0) {
            seq++;
            no = prefix + String.format("%03d", seq);
        }
        return no;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private PilotBatchVO toVO(BizPilotBatch batch) {
        PilotBatchVO vo = new PilotBatchVO();
        vo.setId(batch.getId());
        vo.setBatchNo(batch.getBatchNo());
        vo.setName(batch.getName());
        vo.setBatchName(batch.getBatchName());
        vo.setTaskId(batch.getTaskId());
        vo.setTaskName(batch.getTaskName());
        vo.setRunId(batch.getRunId());
        vo.setStatus(batch.getStatus());
        vo.setProjectCount(batch.getProjectCount());
        vo.setPassCount(batch.getPassCount());
        vo.setFailCount(batch.getFailCount());
        vo.setInsufficientCount(batch.getInsufficientCount());
        vo.setAvgDuration(batch.getAvgDuration());
        vo.setP95Duration(batch.getP95Duration());
        vo.setMaxDuration(batch.getMaxDuration());
        vo.setThroughput(batch.getThroughput());
        vo.setSampleCount(batch.getSampleCount());
        vo.setConsistentCount(batch.getConsistentCount());
        vo.setConsistencyRate(batch.getConsistencyRate());
        vo.setOperator(batch.getOperator());
        vo.setStartTime(batch.getStartTime());
        vo.setEndTime(batch.getEndTime());
        vo.setRemark(batch.getRemark());
        vo.setCreateTime(batch.getCreateTime());
        if (batch.getRunId() != null) {
            BizTaskRun run = runMapper.selectById(batch.getRunId());
            vo.setRoundNo(run == null ? null : run.getRoundNo());
        }
        return vo;
    }

    private String displayName(LoginUser user) {
        if (user == null) {
            return "系统";
        }
        return user.getRealName() == null || user.getRealName().isBlank()
                ? user.getUsername() : user.getRealName();
    }
}
