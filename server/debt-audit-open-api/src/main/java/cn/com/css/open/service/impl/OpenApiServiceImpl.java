package cn.com.css.open.service.impl;

import cn.com.css.biz.entity.BizAuditReport;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRun;
import cn.com.css.biz.mapper.BizAuditReportMapper;
import cn.com.css.biz.mapper.BizIndicatorValueMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunMapper;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;
import cn.com.css.open.dto.OpenDictItemVO;
import cn.com.css.open.dto.OpenIndicatorVO;
import cn.com.css.open.dto.OpenProjectVO;
import cn.com.css.open.dto.OpenReportVO;
import cn.com.css.open.dto.OpenTaskCreateRequest;
import cn.com.css.open.dto.OpenTaskCreateVO;
import cn.com.css.open.dto.OpenTaskStatusVO;
import cn.com.css.open.entity.SysOpenIdempotent;
import cn.com.css.open.mapper.SysOpenIdempotentMapper;
import cn.com.css.open.service.OpenApiService;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * {@link OpenApiService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class OpenApiServiceImpl implements OpenApiService {

    private static final String EXEC_STATUS_NOT_STARTED = "NOT_STARTED";

    private final BizProjectMapper projectMapper;
    private final BizTaskMapper taskMapper;
    private final BizTaskRunMapper runMapper;
    private final BizTaskProjectMapper taskProjectMapper;
    private final BizAuditReportMapper reportMapper;
    private final BizIndicatorValueMapper indicatorValueMapper;
    private final SysDictItemMapper dictItemMapper;
    private final SysOpenIdempotentMapper idempotentMapper;
    private final TransactionTemplate transactionTemplate;

    @Override
    public PageResult<OpenProjectVO> projects(PageQuery query, String keyword, String region, String batch) {
        LambdaQueryWrapper<BizProject> wrapper = new LambdaQueryWrapper<BizProject>()
                .orderByAsc(BizProject::getId);
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(BizProject::getProjectCode, keyword)
                    .or().like(BizProject::getProjectName, keyword));
        }
        if (StringUtils.hasText(region)) {
            wrapper.eq(BizProject::getRegion, region);
        }
        if (StringUtils.hasText(batch)) {
            wrapper.eq(BizProject::getBatch, batch);
        }
        IPage<BizProject> page = projectMapper.selectPage(
                new Page<>(query.safePageNum(), query.safePageSize()), wrapper);
        return PageResult.of(page.getTotal(), page.getRecords().stream().map(this::toProjectVO).toList());
    }

    @Override
    public OpenProjectVO project(Long id) {
        BizProject project = projectMapper.selectById(id);
        if (project == null) {
            throw new BizException("项目不存在或不在当前应用授权范围内");
        }
        return toProjectVO(project);
    }

    @Override
    public List<OpenIndicatorVO> indicators(Long projectId) {
        project(projectId);
        BizIndicatorValue latest = indicatorValueMapper.selectOne(new LambdaQueryWrapper<BizIndicatorValue>()
                .eq(BizIndicatorValue::getProjectId, projectId)
                .orderByDesc(BizIndicatorValue::getRoundNo)
                .orderByDesc(BizIndicatorValue::getId)
                .last("limit 1"));
        if (latest == null) {
            return List.of();
        }
        List<BizIndicatorValue> rows = indicatorValueMapper.selectList(new LambdaQueryWrapper<BizIndicatorValue>()
                .eq(BizIndicatorValue::getProjectId, projectId)
                .eq(BizIndicatorValue::getRoundNo, latest.getRoundNo())
                .orderByAsc(BizIndicatorValue::getIndicatorCode));
        return rows.stream().map(this::toIndicatorVO).toList();
    }

    @Override
    public OpenTaskStatusVO taskStatus(Long taskId) {
        BizTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new BizException("任务不存在或不在当前应用授权范围内");
        }
        OpenTaskStatusVO vo = new OpenTaskStatusVO();
        vo.setTaskId(task.getId());
        vo.setTaskName(task.getName());
        vo.setBatch(task.getBatch());
        vo.setPublishStatus(task.getPublishStatus());
        vo.setExecStatus(task.getExecStatus());
        vo.setProjectCount(task.getProjectCount());
        BizTaskRun run = runMapper.selectLatest(taskId);
        if (run != null) {
            vo.setRunId(run.getId());
            vo.setRoundNo(run.getRoundNo());
            vo.setRunStatus(run.getStatus());
            vo.setTotalCount(run.getTotalCount());
            vo.setPassCount(run.getPassCount());
            vo.setFailCount(run.getFailCount());
            vo.setInsufficientCount(run.getInsufficientCount());
            vo.setStartTime(run.getStartTime());
            vo.setEndTime(run.getEndTime());
        }
        return vo;
    }

    @Override
    public OpenReportVO report(Long id) {
        BizAuditReport report = reportMapper.selectById(id);
        if (report == null) {
            throw new BizException("报告不存在或不在当前应用授权范围内");
        }
        OpenReportVO vo = new OpenReportVO();
        vo.setId(report.getId());
        vo.setReportNo(report.getReportNo());
        vo.setProjectCode(report.getProjectCode());
        vo.setProjectName(report.getProjectName());
        vo.setTaskName(report.getTaskName());
        vo.setConclusion(report.getConclusion());
        vo.setRiskLevel(report.getRiskLevel());
        vo.setStatus(report.getStatus());
        vo.setVersionNo(report.getVersionNo());
        vo.setGeneratedTime(report.getGeneratedTime());
        vo.setFinalizedTime(report.getFinalizedTime());
        vo.setArchivedTime(report.getArchivedTime());
        return vo;
    }

    @Override
    public List<OpenDictItemVO> dictItems(String typeCode) {
        if (!StringUtils.hasText(typeCode)) {
            throw new BizException("请指定字典类型编码");
        }
        List<SysDictItem> items = dictItemMapper.selectListWithTenantFallback(
                new LambdaQueryWrapper<SysDictItem>()
                        .eq(SysDictItem::getTypeCode, typeCode.trim())
                        .eq(SysDictItem::getStatus, 1)
                        .orderByAsc(SysDictItem::getSort)
                        .orderByAsc(SysDictItem::getId));
        return items.stream().map(item -> new OpenDictItemVO(item.getCode(), item.getName())).toList();
    }

    @Override
    public OpenTaskCreateVO createAuditTask(String appKey, OpenTaskCreateRequest request) {
        String requestId = StringUtils.hasText(request.getRequestId()) ? request.getRequestId().trim() : null;
        if (requestId != null) {
            SysOpenIdempotent existed = findIdempotent(appKey, requestId);
            if (existed != null && existed.getResultId() != null) {
                return new OpenTaskCreateVO(existed.getResultId(), request.getName().trim(), requestId, true);
            }
        }
        try {
            Long taskId = transactionTemplate.execute(status -> createTaskInTx(appKey, requestId, request));
            return new OpenTaskCreateVO(taskId, request.getName().trim(), requestId, false);
        } catch (DuplicateKeyException e) {
            SysOpenIdempotent existed = findIdempotent(appKey, requestId);
            if (existed != null && existed.getResultId() != null) {
                return new OpenTaskCreateVO(existed.getResultId(), request.getName().trim(), requestId, true);
            }
            throw new BizException("相同 requestId 正在处理中，请稍后重试");
        }
    }

    private Long createTaskInTx(String appKey, String requestId, OpenTaskCreateRequest request) {
        List<Long> projectIds = request.getProjectIds().stream()
                .filter(Objects::nonNull).distinct().toList();
        if (projectIds.isEmpty()) {
            throw new BizException("请至少选择一个项目");
        }
        Long valid = projectMapper.selectCount(new LambdaQueryWrapper<BizProject>()
                .in(BizProject::getId, projectIds)
                .eq(BizProject::getStatus, 1));
        if (valid == null || valid != projectIds.size()) {
            throw new BizException("存在无效项目，请检查项目编号");
        }

        BizTask task = new BizTask();
        task.setName(request.getName().trim());
        task.setBatch(request.getBatch());
        task.setExecMode("MANUAL");
        task.setPublishStatus(BizTask.STATUS_DRAFT);
        task.setExecStatus(EXEC_STATUS_NOT_STARTED);
        task.setProjectCount(projectIds.size());
        task.setRemark(appendSourceRemark(request.getRemark(), appKey));
        task.setCreateTime(LocalDateTime.now());
        task.setUpdateTime(LocalDateTime.now());
        taskMapper.insert(task);
        taskProjectMapper.insertBatch(task.getId(), projectIds);

        if (requestId != null) {
            SysOpenIdempotent row = new SysOpenIdempotent();
            row.setAppKey(appKey);
            row.setRequestId(requestId);
            row.setApi("POST /api/open/v1/audit-tasks");
            row.setResultId(task.getId());
            row.setCreateTime(LocalDateTime.now());
            idempotentMapper.insert(row);
        }
        return task.getId();
    }

    private SysOpenIdempotent findIdempotent(String appKey, String requestId) {
        return idempotentMapper.selectOne(new LambdaQueryWrapper<SysOpenIdempotent>()
                .eq(SysOpenIdempotent::getAppKey, appKey)
                .eq(SysOpenIdempotent::getRequestId, requestId)
                .last("limit 1"));
    }

    private String appendSourceRemark(String remark, String appKey) {
        String source = "由开放应用 " + appKey + " 创建";
        return StringUtils.hasText(remark) ? remark.trim() + "（" + source + "）" : source;
    }

    private OpenProjectVO toProjectVO(BizProject project) {
        OpenProjectVO vo = new OpenProjectVO();
        vo.setId(project.getId());
        vo.setProjectCode(project.getProjectCode());
        vo.setProjectName(project.getProjectName());
        vo.setRegion(project.getRegion());
        vo.setBatch(project.getBatch());
        vo.setUnit(project.getUnit());
        vo.setProjectType(project.getProjectType());
        vo.setFundField(project.getFundField());
        vo.setApplyAmount(project.getApplyAmount());
        vo.setMaterialCompleteness(project.getMaterialCompleteness());
        vo.setBondTerm(project.getBondTerm());
        vo.setStatus(project.getStatus());
        vo.setCreateTime(project.getCreateTime());
        return vo;
    }

    private OpenIndicatorVO toIndicatorVO(BizIndicatorValue value) {
        OpenIndicatorVO vo = new OpenIndicatorVO();
        vo.setProjectId(value.getProjectId());
        vo.setRoundNo(value.getRoundNo());
        vo.setIndicatorCode(value.getIndicatorCode());
        vo.setIndicatorName(value.getIndicatorName());
        vo.setValueText(value.getValueText());
        vo.setUnit(value.getUnit());
        vo.setConfidence(value.getConfidence());
        vo.setMissingReason(value.getMissingReason());
        vo.setCorrected(value.getCorrected());
        return vo;
    }
}
