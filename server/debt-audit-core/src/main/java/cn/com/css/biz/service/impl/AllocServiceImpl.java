package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.AllocPageResult;
import cn.com.css.biz.dto.AllocProjectVO;
import cn.com.css.biz.dto.AssignRequest;
import cn.com.css.biz.dto.FlowLogVO;
import cn.com.css.biz.dto.ReviewerCandidateVO;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectAssignment;
import cn.com.css.biz.entity.BizProjectFlowLog;
import cn.com.css.biz.entity.BizReviewerRegion;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.mapper.BizProjectAssignmentMapper;
import cn.com.css.biz.mapper.BizProjectFlowLogMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizReviewerRegionMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.AllocService;
import cn.com.css.biz.service.RegionService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AllocServiceImpl implements AllocService {

    private static final String TIER_CITY = "CITY";
    private static final String TIER_PROVINCE = "PROVINCE";
    private static final String ROLE_PROVINCE_ASSIGNER = "PROVINCE_ASSIGNER";
    private static final String ROLE_SYS_ADMIN = "SYS_ADMIN";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final BizProjectAssignmentMapper assignmentMapper;
    private final BizProjectFlowLogMapper flowLogMapper;
    private final BizReviewerRegionMapper reviewerRegionMapper;
    private final BizTaskMapper taskMapper;
    private final BizProjectMapper projectMapper;
    private final BizTaskProjectMapper taskProjectMapper;
    private final BizTaskRunProjectMapper runProjectMapper;
    private final RegionService regionService;

    @Override
    public AllocPageResult page(PageQuery query, String tab, String projectName, String projectCode,
                                String keyword, String region, String regionCode,
                                String status, Long taskId, String tier) {
        boolean assigned = "assigned".equalsIgnoreCase(tab);
        String tierScope = currentTierScope(tier);
        String code = StringUtils.hasText(regionCode) ? regionCode.trim()
                : regionService.resolveCode(region, null);
        List<String> regionCodes = null;
        List<String> regionNames = null;
        String regionText = StringUtils.hasText(region) ? region.trim() : null;
        if (code != null) {
            regionCodes = regionService.scopeCodes(code);
            regionNames = regionService.scopeNames(code);
            regionText = null;
        }

        long pendingTotal = countTab(false, taskId, tierScope);
        long assignedTotal = countTab(true, taskId, tierScope);

        Page<AllocProjectVO> page = new Page<>(query.safePageNum(), query.safePageSize());
        IPage<AllocProjectVO> result = assignmentMapper.selectAllocPage(page, assigned,
                trimToNull(projectName), trimToNull(projectCode), trimToNull(keyword), regionText,
                regionCodes, regionNames, trimToNull(status), taskId, tierScope);
        List<AllocProjectVO> records = result.getRecords();
        records.forEach(this::fillFlowNode);
        return AllocPageResult.of(result.getTotal(), records, pendingTotal, assignedTotal);
    }

    private long countTab(boolean assigned, Long taskId, String tierScope) {
        Page<AllocProjectVO> countPage = new Page<>(1, 1);
        IPage<AllocProjectVO> result = assignmentMapper.selectAllocPage(countPage, assigned,
                null, null, null, null, null, null, null, taskId, tierScope);
        return result.getTotal();
    }

    private String currentTierScope(String requestedTier) {
        LoginUser user = CurrentUserHolder.get();
        Set<String> roles = user == null || user.getRoles() == null
                ? Set.of() : Set.copyOf(user.getRoles());
        boolean admin = roles.contains(ROLE_SYS_ADMIN);
        if (!admin && roles.contains(ROLE_PROVINCE_ASSIGNER)) {
            return TIER_PROVINCE;
        }
        String tier = trimToNull(requestedTier);
        if (TIER_PROVINCE.equalsIgnoreCase(tier)) {
            return TIER_PROVINCE;
        }
        if (TIER_CITY.equalsIgnoreCase(tier)) {
            return TIER_CITY;
        }
        return null;
    }

    private void ensureTierAllowed(TaskContext context) {
        LoginUser user = CurrentUserHolder.get();
        Set<String> roles = user == null || user.getRoles() == null
                ? Set.of() : Set.copyOf(user.getRoles());
        if (!roles.contains(ROLE_SYS_ADMIN) && roles.contains(ROLE_PROVINCE_ASSIGNER)
                && !TIER_PROVINCE.equals(context.tier())) {
            throw new BizException("省厅项目分配岗只能分配省厅审核层级的任务项目");
        }
    }

    private void fillFlowNode(AllocProjectVO row) {
        if (BizProjectAssignment.FLOW_RETURNED.equals(row.getFlowStatus())) {
            row.setFlowNode(TIER_PROVINCE.equals(row.getAuditTier())
                    ? "RETURN_CITY" : "RETURN_COUNTY");
        } else if (BizProjectAssignment.FLOW_PROVINCE_REPORTED.equals(row.getFlowStatus())) {
            row.setFlowNode("PROVINCE_REPORTED");
        } else if (BizProjectAssignment.FLOW_REVIEW_DONE.equals(row.getFlowStatus())) {
            row.setFlowNode("REVIEW_DONE");
        } else if (BizProjectAssignment.FLOW_REVIEW_PENDING.equals(row.getFlowStatus())) {
            row.setFlowNode("REVIEW_PENDING");
        } else if (BizProjectAssignment.FLOW_AI_PENDING.equals(row.getFlowStatus())) {
            row.setFlowNode("AI_PENDING");
        } else {
            row.setFlowNode("PENDING");
        }
    }

    @Override
    public List<ReviewerCandidateVO> reviewers(Long taskId, Long projectId,
                                                String regionCode, String tier) {
        String resolvedRegionCode = trimToNull(regionCode);
        String resolvedTier = normalizeTier(tier);

        if (taskId != null && projectId != null) {
            BizTask task = requireTask(taskId);
            BizProject project = requireProject(projectId);
            TaskContext context = buildTaskContext(task, project);
            resolvedRegionCode = context.regionCode();
            resolvedTier = context.tier();
        }

        if (!StringUtils.hasText(resolvedRegionCode)) {
            return List.of();
        }
        LoginUser user = CurrentUserHolder.get();
        Long tenantId = user == null ? null : user.getTenantId();
        if (tenantId == null) {
            return List.of();
        }

        List<String> ancestorCodes = regionService.ancestorCodes(resolvedRegionCode);
        if (ancestorCodes.isEmpty()) {
            return List.of();
        }
        List<ReviewerCandidateVO> candidates = assignmentMapper.selectCandidates(
                tenantId, resolvedTier, ancestorCodes);
        for (ReviewerCandidateVO candidate : candidates) {
            if (StringUtils.hasText(candidate.getRegionCodes())) {
                List<String> names = new ArrayList<>();
                for (String code : candidate.getRegionCodes().split(",")) {
                    String name = regionService.nameOf(code.trim());
                    if (name != null) {
                        names.add(name);
                    }
                }
                candidate.setRegionNames(String.join("、", names));
            }
        }
        return candidates;
    }

    @Override
    @Transactional
    public int assign(AssignRequest request, boolean reassign, String assignType) {
        LoginUser operator = requireUser();
        if (request == null || request.getItems() == null || request.getItems().isEmpty()) {
            throw new BizException("请选择需要分配的项目");
        }
        Long assigneeId = request.getAssigneeId();
        if (assigneeId == null) {
            throw new BizException("请选择审核人员");
        }
        String comment = trimToNull(request.getComment());
        String type = normalizeAssignType(assignType != null ? assignType : request.getAssignType());

        Map<Long, BizTask> taskCache = new HashMap<>();
        Map<Long, BizProject> projectCache = new HashMap<>();
        Map<Long, List<Long>> taskProjectCache = new HashMap<>();
        List<BizReviewerRegion> reviewerRegions = reviewerRegionMapper.selectList(
                new LambdaQueryWrapper<BizReviewerRegion>()
                        .eq(BizReviewerRegion::getUserId, assigneeId));
        if (reviewerRegions.isEmpty()) {
            throw new BizException("所选审核人员尚未配置审核区划");
        }
        // 审核人至少存在一条区划授权；逐项校验层级与区划覆盖关系。

        int affected = 0;
        Set<String> processed = new LinkedHashSet<>();
        for (AssignRequest.Item item : request.getItems()) {
            if (item == null || item.getTaskId() == null || item.getProjectId() == null) {
                throw new BizException("分配项目参数不完整");
            }
            String key = item.getTaskId() + "@" + item.getProjectId();
            if (!processed.add(key)) {
                continue;
            }

            BizTask task = taskCache.computeIfAbsent(item.getTaskId(), this::requireTask);
            BizProject project = projectCache.computeIfAbsent(item.getProjectId(), this::requireProject);
            List<Long> boundProjectIds = taskProjectCache.computeIfAbsent(task.getId(),
                    taskProjectMapper::selectProjectIds);
            if (!boundProjectIds.contains(project.getId())) {
                throw new BizException("项目不在当前任务清单中：" + project.getProjectCode());
            }

            TaskContext context = buildTaskContext(task, project);
            ensureTierAllowed(context);
            if (!isReviewerAuthorized(reviewerRegions, context)) {
                throw new BizException("审核人员无权审核该区划/层级项目：" + project.getProjectCode());
            }

            BizProjectAssignment existing = assignmentMapper.selectOne(
                    new LambdaQueryWrapper<BizProjectAssignment>()
                            .eq(BizProjectAssignment::getTaskId, task.getId())
                            .eq(BizProjectAssignment::getProjectId, project.getId())
                            .last("LIMIT 1"));
            if (reassign) {
                if (existing == null) {
                    throw new BizException("项目尚未分配，不能改派：" + project.getProjectCode());
                }
                if (Objects.equals(existing.getAssigneeId(), assigneeId)) {
                    throw new BizException("新审核人与原审核人相同：" + project.getProjectCode());
                }
                ensureReviewNotDone(task.getId(), project.getId());
            } else if (existing != null) {
                throw new BizException("项目已分配，请使用改派：" + project.getProjectCode());
            }

            ReviewerCandidateVO candidate = findCandidate(context, assigneeId);
            if (candidate == null) {
                throw new BizException("审核人员不在该项目的候选范围内：" + project.getProjectCode());
            }
            String assigneeName = candidate.getRealName();
            LocalDateTime now = LocalDateTime.now();

            Long fromId = existing == null ? null : existing.getAssigneeId();
            String fromName = existing == null ? null : existing.getAssigneeName();
            BizProjectAssignment current = existing != null ? existing : new BizProjectAssignment();
            current.setTaskId(task.getId());
            current.setProjectId(project.getId());
            current.setAuditTier(context.tier());
            current.setRegionCode(context.regionCode());
            current.setRegionName(context.regionName());
            current.setAssigneeId(assigneeId);
            current.setAssigneeName(assigneeName);
            current.setAssignedBy(operator.getUserId());
            current.setAssignedByName(operator.getRealName());
            current.setAssignType(type);
            current.setAssignedAt(now);
            if (existing == null) {
                BizTaskRunProject latestRun = latestRun(task.getId(), project.getId());
                current.setFlowRunProjectId(latestRun == null ? null : latestRun.getId());
                current.setFlowStatus(resolveInitialFlowStatus(latestRun, context.tier()));
                assignmentMapper.insert(current);
            } else {
                assignmentMapper.updateById(current);
            }

            BizProjectFlowLog log = new BizProjectFlowLog();
            log.setTaskId(task.getId());
            log.setProjectId(project.getId());
            log.setAction(reassign
                    ? BizProjectFlowLog.ACTION_REASSIGN
                    : BizProjectFlowLog.ACTION_ASSIGN);
            log.setFromTier(context.tier());
            log.setToTier(context.tier());
            if (!reassign && BizProjectAssignment.TYPE_REGION.equals(type)) {
                log.setAction(BizProjectFlowLog.ACTION_REGION_ASSIGN);
            }
            log.setFromAssigneeId(fromId);
            log.setFromAssigneeName(fromName);
            log.setToAssigneeId(assigneeId);
            log.setToAssigneeName(assigneeName);
            log.setRegionCode(context.regionCode());
            log.setRegionName(context.regionName());
            log.setComment(comment);
            log.setOperatorId(operator.getUserId());
            log.setOperatorName(operator.getRealName());
            flowLogMapper.insert(log);
            affected++;
        }
        return affected;
    }

    @Override
    public List<FlowLogVO> flowLogs(Long taskId, Long projectId) {
        if (taskId == null || projectId == null) {
            throw new BizException("任务和项目不能为空");
        }
        List<Long> boundProjectIds = taskProjectMapper.selectProjectIds(taskId);
        if (boundProjectIds == null || !boundProjectIds.contains(projectId)) {
            throw new BizException("项目不在当前任务清单中");
        }

        // 分层任务承载省市流转：省级任务查看同一项目时，同时展示市级任务留下的上报/退回记录。
        List<BizProjectFlowLog> rows = flowLogMapper.selectList(
                new LambdaQueryWrapper<BizProjectFlowLog>()
                        .eq(BizProjectFlowLog::getProjectId, projectId)
                        .orderByAsc(BizProjectFlowLog::getId));
        Set<Long> taskIds = rows.stream().map(BizProjectFlowLog::getTaskId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, BizTask> taskMap = taskIds.isEmpty()
                ? Map.of()
                : taskMapper.selectBatchIds(taskIds).stream()
                .collect(Collectors.toMap(BizTask::getId, task -> task, (a, b) -> a));

        List<FlowLogVO> result = new ArrayList<>();
        for (BizProjectFlowLog row : rows) {
            FlowLogVO vo = new FlowLogVO();
            vo.setId(row.getId());
            vo.setTaskId(row.getTaskId());
            vo.setProjectId(row.getProjectId());
            BizTask task = taskMap.get(row.getTaskId());
            if (task != null) {
                vo.setTaskName(task.getName());
                vo.setAuditTier(resolveTier(task.getConfigJson()));
            }
            vo.setAction(row.getAction());
            vo.setFromTier(row.getFromTier());
            vo.setToTier(row.getToTier());
            vo.setFromAssigneeId(row.getFromAssigneeId());
            vo.setFromAssigneeName(row.getFromAssigneeName());
            vo.setToAssigneeId(row.getToAssigneeId());
            vo.setToAssigneeName(row.getToAssigneeName());
            vo.setRegionCode(row.getRegionCode());
            vo.setRegionName(row.getRegionName());
            vo.setComment(row.getComment());
            vo.setOperatorId(row.getOperatorId());
            vo.setOperatorName(row.getOperatorName());
            vo.setCreateTime(row.getCreateTime());
            result.add(vo);
        }
        return result;
    }

    private boolean isReviewerAuthorized(List<BizReviewerRegion> reviewerRegions, TaskContext context) {
        if (!TIER_CITY.equals(context.tier()) && !TIER_PROVINCE.equals(context.tier())) {
            return false;
        }
        List<String> ancestors = regionService.ancestorCodes(context.regionCode());
        return reviewerRegions.stream().anyMatch(row ->
                context.tier().equals(row.getReviewerTier())
                        && ancestors.contains(row.getRegionCode()));
    }

    private ReviewerCandidateVO findCandidate(TaskContext context, Long assigneeId) {
        return reviewers(null, null, context.regionCode(), context.tier()).stream()
                .filter(candidate -> assigneeId.equals(candidate.getUserId()))
                .findFirst()
                .orElse(null);
    }

    private void ensureReviewNotDone(Long taskId, Long projectId) {
        BizTaskRunProject latest = latestRun(taskId, projectId);
        if (latest != null && BizTaskRunProject.REVIEW_DONE.equals(latest.getReviewStatus())) {
            throw new BizException("项目已完成复核，不能改派");
        }
    }

    private BizTaskRunProject latestRun(Long taskId, Long projectId) {
        return runProjectMapper.selectOne(
                new LambdaQueryWrapper<BizTaskRunProject>()
                        .eq(BizTaskRunProject::getTaskId, taskId)
                        .eq(BizTaskRunProject::getProjectId, projectId)
                        .orderByDesc(BizTaskRunProject::getId)
                        .last("LIMIT 1"));
    }

    private String resolveInitialFlowStatus(BizTaskRunProject latest, String tier) {
        if (latest == null || latest.getStatus() == null
                || BizTaskRunProject.STATUS_PENDING.equals(latest.getStatus())
                || BizTaskRunProject.STATUS_RUNNING.equals(latest.getStatus())) {
            return BizProjectAssignment.FLOW_AI_PENDING;
        }
        if (BizTaskRunProject.REVIEW_DONE.equals(latest.getReviewStatus())) {
            if (BizTaskRunProject.RESULT_PASS.equals(latest.getReviewResult())) {
                return TIER_CITY.equals(tier)
                        ? BizProjectAssignment.FLOW_PROVINCE_REPORTED
                        : BizProjectAssignment.FLOW_REVIEW_DONE;
            }
            return BizProjectAssignment.FLOW_RETURNED;
        }
        if (BizTaskRunProject.REVIEW_DOING.equals(latest.getReviewStatus())) {
            return BizProjectAssignment.FLOW_REVIEW_PENDING;
        }
        return BizProjectAssignment.FLOW_REVIEW_PENDING;
    }

    private TaskContext buildTaskContext(BizTask task, BizProject project) {
        String tier = resolveTier(task.getConfigJson());
        String regionCode = StringUtils.hasText(project.getRegionCode())
                ? project.getRegionCode().trim()
                : regionService.resolveCode(project.getRegion(), project.getProjectCode());
        String regionName = StringUtils.hasText(project.getRegion())
                ? project.getRegion().trim()
                : regionService.nameOf(regionCode);
        return new TaskContext(tier, regionCode, regionName);
    }

    private String resolveTier(String configJson) {
        if (!StringUtils.hasText(configJson)) {
            return TIER_CITY;
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(configJson);
            String tier = node.path("auditTier").asText(TIER_CITY);
            return TIER_PROVINCE.equalsIgnoreCase(tier) ? TIER_PROVINCE : TIER_CITY;
        } catch (Exception ignored) {
            return TIER_CITY;
        }
    }

    private String normalizeTier(String tier) {
        if (TIER_PROVINCE.equalsIgnoreCase(tier)) {
            return TIER_PROVINCE;
        }
        return TIER_CITY;
    }

    private String normalizeAssignType(String type) {
        return BizProjectAssignment.TYPE_REGION.equalsIgnoreCase(type)
                ? BizProjectAssignment.TYPE_REGION
                : BizProjectAssignment.TYPE_SINGLE;
    }

    private BizTask requireTask(Long taskId) {
        BizTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new BizException("任务不存在：" + taskId);
        }
        return task;
    }

    private BizProject requireProject(Long projectId) {
        BizProject project = projectMapper.selectById(projectId);
        if (project == null) {
            throw new BizException("项目不存在：" + projectId);
        }
        return project;
    }

    private LoginUser requireUser() {
        LoginUser user = CurrentUserHolder.get();
        if (user == null || user.getUserId() == null) {
            throw new BizException("登录状态已失效");
        }
        return user;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private record TaskContext(String tier, String regionCode, String regionName) {
    }
}
