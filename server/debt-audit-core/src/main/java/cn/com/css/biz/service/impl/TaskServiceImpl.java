package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.SaveTaskRequest;
import cn.com.css.biz.dto.TaskDetailVO;
import cn.com.css.biz.dto.TaskVO;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizAuditReport;
import cn.com.css.biz.entity.BizProjectAssignment;
import cn.com.css.biz.entity.BizProjectFlowLog;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRun;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.mapper.BizAuditReportMapper;
import cn.com.css.biz.mapper.BizProjectAssignmentMapper;
import cn.com.css.biz.mapper.BizProjectFlowLogMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.TaskService;
import cn.com.css.biz.service.TaskWorkflowGateway;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class TaskServiceImpl implements TaskService {

    private static final String EXEC_STATUS_NOT_STARTED = "NOT_STARTED";
    private static final ObjectMapper CONFIG_MAPPER = new ObjectMapper();

    private final BizTaskMapper taskMapper;
    private final BizProjectMapper projectMapper;
    private final BizTaskProjectMapper taskProjectMapper;
    private final BizTaskRunMapper taskRunMapper;
    private final BizTaskRunProjectMapper taskRunProjectMapper;
    private final BizProjectAssignmentMapper assignmentMapper;
    private final BizProjectFlowLogMapper flowLogMapper;
    private final BizAuditReportMapper reportMapper;
    private final ObjectProvider<TaskWorkflowGateway> workflowGateway;

    @Override
    public PageResult<TaskVO> page(PageQuery query, String keyword, String publishStatus) {
        Page<TaskVO> page = new Page<>(query.safePageNum(), query.safePageSize());
        IPage<TaskVO> result = taskMapper.selectTaskPage(page, keyword, publishStatus);
        result.getRecords().forEach(this::fillListMetadata);
        return PageResult.of(result.getTotal(), result.getRecords());
    }

    @Override
    public TaskDetailVO detail(Long id) {
        BizTask task = requireAccessible(id);
        TaskDetailVO vo = new TaskDetailVO();
        vo.setId(task.getId());
        vo.setName(task.getName());
        vo.setBatch(task.getBatch());
        vo.setExecMode(task.getExecMode());
        vo.setPublishStatus(task.getPublishStatus());
        vo.setProjectCount(task.getProjectCount());
        vo.setRemark(task.getRemark());
        vo.setConfigJson(task.getConfigJson());
        vo.setWorkflowId(task.getWorkflowId());
        vo.setProjectIds(taskProjectMapper.selectProjectIds(id));
        return vo;
    }

    @Transactional
    @Override
    public Long create(SaveTaskRequest request) {
        LoginUser user = CurrentUserHolder.get();
        List<Long> projectIds = normalizeIds(request.getProjectIds());
        validateProjects(projectIds);

        BizTask task = new BizTask();
        task.setName(request.getName().trim());
        task.setBatch(request.getBatch());
        task.setExecMode(request.getExecMode() == null ? "MANUAL" : request.getExecMode());
        task.setPublishStatus(BizTask.STATUS_DRAFT);
        task.setExecStatus(EXEC_STATUS_NOT_STARTED);
        task.setProjectCount(projectIds.size());
        task.setDeptId(user.getDeptId());
        task.setCreateBy(user.getUserId());
        task.setWorkflowId(requireRunnableWorkflow(request.getWorkflowId()));
        task.setRemark(request.getRemark());
        task.setConfigJson(request.getConfigJson());
        task.setCreateTime(LocalDateTime.now());
        task.setUpdateTime(LocalDateTime.now());
        taskMapper.insert(task);
        bindProjects(task.getId(), projectIds);
        return task.getId();
    }

    @Transactional
    @Override
    public void update(Long id, SaveTaskRequest request) {
        BizTask task = requireAccessible(id);
        ensureEditable(task);
        List<Long> projectIds = normalizeIds(request.getProjectIds());
        validateProjects(projectIds);
        Long workflowId = requireRunnableWorkflow(request.getWorkflowId());

        BizTask update = new BizTask();
        update.setId(id);
        update.setName(request.getName().trim());
        update.setBatch(request.getBatch());
        update.setExecMode(request.getExecMode() == null ? "MANUAL" : request.getExecMode());
        update.setRemark(request.getRemark());
        update.setConfigJson(request.getConfigJson());
        update.setProjectCount(projectIds.size());
        update.setUpdateTime(LocalDateTime.now());
        taskMapper.updateById(update);
        // updateById 忽略空值，解绑流程需显式置空
        if (workflowId == null) {
            taskMapper.update(null, new LambdaUpdateWrapper<BizTask>()
                    .eq(BizTask::getId, id)
                    .set(BizTask::getWorkflowId, null));
        } else {
            BizTask bind = new BizTask();
            bind.setId(id);
            bind.setWorkflowId(workflowId);
            taskMapper.updateById(bind);
        }

        reconcileAssignmentsOnUpdate(id, projectIds, request.getConfigJson());
        taskProjectMapper.deleteByTaskId(id);
        bindProjects(id, projectIds);
    }

    @Override
    public void publish(Long id) {
        BizTask task = requireAccessible(id);
        if (BizTask.STATUS_PUBLISHED.equals(task.getPublishStatus())) {
            throw new BizException("任务已发布");
        }
        int count = task.getProjectCount() == null ? 0 : task.getProjectCount();
        if (count <= 0) {
            throw new BizException("请先为任务添加项目后再发布");
        }
        updateStatus(id, BizTask.STATUS_PUBLISHED);
    }

    @Override
    public void disable(Long id) {
        BizTask task = requireAccessible(id);
        if (!BizTask.STATUS_PUBLISHED.equals(task.getPublishStatus())) {
            throw new BizException("仅已发布任务可停用");
        }
        updateStatus(id, BizTask.STATUS_DISABLED);
    }

    @Transactional
    @Override
    public void delete(Long id) {
        BizTask task = requireAccessible(id);
        if (BizTask.STATUS_PUBLISHED.equals(task.getPublishStatus())) {
            throw new BizException("已发布任务需先停用后才能删除");
        }

        List<String> historyTypes = new ArrayList<>();
        long runCount = taskRunMapper.selectCount(new LambdaQueryWrapper<BizTaskRun>()
                .eq(BizTaskRun::getTaskId, id));
        long runProjectCount = taskRunProjectMapper.selectCount(new LambdaQueryWrapper<BizTaskRunProject>()
                .eq(BizTaskRunProject::getTaskId, id));
        if (runCount > 0 || runProjectCount > 0) {
            historyTypes.add("执行");
        }

        long reviewCount = taskRunProjectMapper.selectCount(new LambdaQueryWrapper<BizTaskRunProject>()
                .eq(BizTaskRunProject::getTaskId, id)
                .and(wrapper -> wrapper
                        .ne(BizTaskRunProject::getReviewStatus, BizTaskRunProject.REVIEW_PENDING)
                        .or().isNotNull(BizTaskRunProject::getReviewResult)
                        .or().isNotNull(BizTaskRunProject::getReviewerId)
                        .or().isNotNull(BizTaskRunProject::getReviewTime)
                        .or().gt(BizTaskRunProject::getConfirmedCount, 0)));
        if (reviewCount > 0) {
            historyTypes.add("复核");
        }

        long reportCount = reportMapper.selectCount(new LambdaQueryWrapper<BizAuditReport>()
                .eq(BizAuditReport::getTaskId, id));
        if (reportCount > 0) {
            historyTypes.add("报告");
        }

        long assignmentCount = assignmentMapper.selectCount(new LambdaQueryWrapper<BizProjectAssignment>()
                .eq(BizProjectAssignment::getTaskId, id));
        long flowLogCount = flowLogMapper.selectCount(new LambdaQueryWrapper<BizProjectFlowLog>()
                .eq(BizProjectFlowLog::getTaskId, id));
        if (assignmentCount > 0 || flowLogCount > 0) {
            historyTypes.add("项目分配与流转");
        }

        if (!historyTypes.isEmpty()) {
            throw new BizException("该任务已存在" + String.join("、", historyTypes)
                    + "记录，为保留审计与流转轨迹不能删除；可停用任务");
        }

        taskProjectMapper.deleteByTaskId(id);
        taskMapper.deleteById(id);
    }

    private void updateStatus(Long id, String publishStatus) {
        BizTask update = new BizTask();
        update.setId(id);
        update.setPublishStatus(publishStatus);
        update.setUpdateTime(LocalDateTime.now());
        taskMapper.updateById(update);
    }

    private void ensureEditable(BizTask task) {
        if (!BizTask.STATUS_DRAFT.equals(task.getPublishStatus())
                && !BizTask.STATUS_DISABLED.equals(task.getPublishStatus())) {
            throw new BizException("仅草稿或已停用任务可编辑");
        }
    }

    @Override
    public BizTask requireAccessible(Long id) {
        BizTask task = taskMapper.selectById(id);
        if (task == null) {
            throw new BizException("任务不存在");
        }
        LoginUser user = CurrentUserHolder.get();
        boolean admin = user.getRoles() != null && user.getRoles().contains("SYS_ADMIN");
        if (!admin && task.getDeptId() != null && !task.getDeptId().equals(user.getDeptId())) {
            throw new BizException("无权操作该任务");
        }
        return task;
    }

    private void reconcileAssignmentsOnUpdate(Long taskId, List<Long> newProjectIds,
                                               String configJson) {
        Set<Long> nextIds = new HashSet<>(newProjectIds);
        List<BizProjectAssignment> assignments = assignmentMapper.selectList(
                new LambdaQueryWrapper<BizProjectAssignment>()
                        .eq(BizProjectAssignment::getTaskId, taskId));
        LoginUser operator = CurrentUserHolder.get();

        for (BizProjectAssignment assignment : assignments) {
            if (nextIds.contains(assignment.getProjectId())) {
                continue;
            }
            BizProjectFlowLog log = new BizProjectFlowLog();
            log.setTaskId(taskId);
            log.setProjectId(assignment.getProjectId());
            log.setAction(BizProjectFlowLog.ACTION_PROJECT_REMOVED);
            log.setFromAssigneeId(assignment.getAssigneeId());
            log.setFromAssigneeName(assignment.getAssigneeName());
            log.setRegionCode(assignment.getRegionCode());
            log.setRegionName(assignment.getRegionName());
            log.setComment("任务项目清单调整，该项目被移出");
            if (operator != null) {
                log.setOperatorId(operator.getUserId());
                log.setOperatorName(operator.getRealName());
            }
            flowLogMapper.insert(log);
            assignmentMapper.deleteById(assignment.getId());
        }

        String auditTier = resolveAuditTier(configJson);
        List<BizProject> projects = newProjectIds.isEmpty() ? List.of()
                : projectMapper.selectBatchIds(newProjectIds);
        for (BizProject project : projects) {
            assignmentMapper.update(null, new LambdaUpdateWrapper<BizProjectAssignment>()
                    .eq(BizProjectAssignment::getTaskId, taskId)
                    .eq(BizProjectAssignment::getProjectId, project.getId())
                    .set(BizProjectAssignment::getAuditTier, auditTier)
                    .set(BizProjectAssignment::getRegionCode, project.getRegionCode())
                    .set(BizProjectAssignment::getRegionName, project.getRegion()));
        }
    }

    private String resolveAuditTier(String configJson) {
        if (configJson == null || configJson.isBlank()) {
            return "CITY";
        }
        try {
            String tier = CONFIG_MAPPER.readTree(configJson).path("auditTier").asText("CITY");
            return "PROVINCE".equalsIgnoreCase(tier) ? "PROVINCE" : "CITY";
        } catch (Exception ignored) {
            return "CITY";
        }
    }

    private void bindProjects(Long taskId, List<Long> projectIds) {
        if (!projectIds.isEmpty()) {
            taskProjectMapper.insertBatch(taskId, projectIds);
        }
    }

    /**
     * 绑定前校验流程可执行：避免保存一个已停用或不可用的流程，执行时才失败。
     */
    private Long requireRunnableWorkflow(Long workflowId) {
        if (workflowId == null) {
            return null;
        }
        TaskWorkflowGateway gateway = workflowGateway.getIfAvailable();
        if (gateway == null) {
            throw new BizException("工作流模块未装配，暂不支持绑定执行流程");
        }
        String reason = gateway.checkRunnable(workflowId);
        if (reason != null) {
            throw new BizException(reason);
        }
        return workflowId;
    }

    /**
     * 列表扩展字段均来自既有配置和执行记录，不写入原型演示用的固定增减数。
     */
    private void fillListMetadata(TaskVO vo) {
        JsonNode config = readConfig(vo.getConfigJson());
        if (config != null) {
            vo.setRegion(textOrNull(config.path("scope").path("region")));
            vo.setRegionCode(textOrNull(config.path("scope").path("regionCode")));
            vo.setAuditTier(textOrNull(config.path("auditTier")));
        }

        BizTaskRun latestRun = taskRunMapper.selectLatest(vo.getId());
        if (latestRun == null || latestRun.getId() == null) {
            return;
        }

        Set<Long> currentIds = new HashSet<>(taskProjectMapper.selectProjectIds(vo.getId()));
        // 增量轮次只包含本次事件项目，不能直接用最新一轮集合做差，否则未参与本轮的旧项目会被误报为移出。
        // 基线取最近一次全量轮次及其后的增量轮次并集。
        Set<Long> baselineIds = new HashSet<>(
                taskRunProjectMapper.selectBaselineProjectIds(vo.getId()));
        vo.setAddedCount((int) currentIds.stream().filter(id -> !baselineIds.contains(id)).count());
        vo.setRemovedCount((int) baselineIds.stream().filter(id -> !currentIds.contains(id)).count());
    }

    private JsonNode readConfig(String configJson) {
        if (configJson == null || configJson.isBlank()) {
            return null;
        }
        try {
            return CONFIG_MAPPER.readTree(configJson);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String textOrNull(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String text = node.asText();
        return text == null || text.isBlank() ? null : text.trim();
    }

    private List<Long> normalizeIds(List<Long> ids) {
        if (ids == null) {
            return List.of();
        }
        return ids.stream().filter(Objects::nonNull).distinct().toList();
    }

    private void validateProjects(List<Long> projectIds) {
        if (projectIds.isEmpty()) {
            return;
        }
        Long count = projectMapper.selectCount(new LambdaQueryWrapper<BizProject>()
                .in(BizProject::getId, projectIds)
                .eq(BizProject::getStatus, 1));
        if (count == null || count != projectIds.size()) {
            throw new BizException("存在无效项目，请重新选择");
        }
    }
}
