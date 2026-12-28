package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.FlowActionRequest;
import cn.com.css.biz.dto.ReviewFlowResultVO;
import cn.com.css.biz.entity.BizProjectAssignment;
import cn.com.css.biz.entity.BizProjectFlowLog;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.mapper.BizProjectAssignmentMapper;
import cn.com.css.biz.mapper.BizProjectFlowLogMapper;
import cn.com.css.biz.mapper.BizTaskMapper;
import cn.com.css.biz.mapper.BizTaskProjectMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.AllocFlowService;
import cn.com.css.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AllocFlowServiceImpl implements AllocFlowService {

    private static final String TIER_CITY = "CITY";
    private static final String TIER_PROVINCE = "PROVINCE";
    private static final Set<String> REVIEWER_ROLES = Set.of("CITY_REVIEWER", "PROVINCE_REVIEWER");
    private static final Set<String> ADMIN_ROLES = Set.of("SYS_ADMIN");
    private static final Set<String> REPORT_ALLOWED_STATUS = Set.of(
            BizProjectAssignment.FLOW_AI_PENDING,
            BizProjectAssignment.FLOW_REVIEW_PENDING,
            BizProjectAssignment.FLOW_RETURNED,
            BizProjectAssignment.FLOW_PROVINCE_REPORTED);
    private static final Set<String> PROVINCE_DONE_ALLOWED_STATUS = Set.of(
            BizProjectAssignment.FLOW_AI_PENDING,
            BizProjectAssignment.FLOW_REVIEW_PENDING,
            BizProjectAssignment.FLOW_RETURNED,
            BizProjectAssignment.FLOW_PROVINCE_REPORTED,
            BizProjectAssignment.FLOW_REVIEW_DONE);
    private static final Set<String> RETURN_ALLOWED_STATUS = Set.of(
            BizProjectAssignment.FLOW_AI_PENDING,
            BizProjectAssignment.FLOW_REVIEW_PENDING,
            BizProjectAssignment.FLOW_PROVINCE_REPORTED,
            BizProjectAssignment.FLOW_RETURNED,
            BizProjectAssignment.FLOW_REVIEW_DONE);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final BizProjectAssignmentMapper assignmentMapper;
    private final BizProjectFlowLogMapper flowLogMapper;
    private final BizTaskRunProjectMapper runProjectMapper;
    private final BizTaskProjectMapper taskProjectMapper;
    private final BizTaskMapper taskMapper;

    @Override
    @Transactional
    public ReviewFlowResultVO onReviewCompleted(BizTaskRunProject runProject, String finalResult,
                                                String opinion, LoginUser operator) {
        if (runProject == null) {
            return null;
        }
        BizProjectAssignment assignment = findAssignment(runProject.getTaskId(), runProject.getProjectId());
        if (assignment == null) {
            // 管理员或历史未分配项目的复核不进入分配流转状态机。
            return null;
        }

        String tier = resolveTier(assignment);
        String comment = trimToNull(opinion);
        LocalDateTime now = LocalDateTime.now();

        if (BizTaskRunProject.RESULT_PASS.equals(finalResult)) {
            if (TIER_CITY.equals(tier)) {
                String targetStatus = BizProjectAssignment.FLOW_PROVINCE_REPORTED;
                if (isSameTransition(assignment, runProject.getId(), targetStatus)) {
                    return buildResult(assignment, runProject.getId(), tier, TIER_PROVINCE,
                            BizProjectFlowLog.ACTION_REPORT_PROVINCE, targetStatus, comment, false);
                }
                return apply(assignment, runProject.getId(), tier, TIER_PROVINCE,
                        BizProjectFlowLog.ACTION_REPORT_PROVINCE, targetStatus, comment, now, false,
                        REPORT_ALLOWED_STATUS);
            }
            String targetStatus = BizProjectAssignment.FLOW_REVIEW_DONE;
            if (isSameTransition(assignment, runProject.getId(), targetStatus)) {
                return buildResult(assignment, runProject.getId(), tier, tier,
                        BizProjectFlowLog.ACTION_REVIEW_COMPLETE, targetStatus, comment, false);
            }
            ensureCityReportedToProvince(runProject.getProjectId());
            return apply(assignment, runProject.getId(), tier, tier,
                    BizProjectFlowLog.ACTION_REVIEW_COMPLETE, targetStatus, comment, now, false,
                    PROVINCE_DONE_ALLOWED_STATUS);
        }

        String target = TIER_PROVINCE.equals(tier)
                ? BizProjectAssignment.TARGET_CITY
                : BizProjectAssignment.TARGET_COUNTY;
        String action = TIER_PROVINCE.equals(tier)
                ? BizProjectFlowLog.ACTION_RETURN_CITY
                : BizProjectFlowLog.ACTION_RETURN_COUNTY;
        String targetStatus = BizProjectAssignment.FLOW_RETURNED;
        if (isSameTransition(assignment, runProject.getId(), targetStatus)) {
            return buildResult(assignment, runProject.getId(), tier, target, action,
                    targetStatus, comment, true);
        }
        return apply(assignment, runProject.getId(), tier, target, action,
                targetStatus, comment, now, true, RETURN_ALLOWED_STATUS);
    }

    @Override
    @Transactional
    public ReviewFlowResultVO reportToProvince(FlowActionRequest request) {
        BizProjectAssignment assignment = requireManualAssignment(request);
        BizTaskRunProject runProject = requireLatestDoneReview(request);
        if (!BizTaskRunProject.RESULT_PASS.equals(runProject.getReviewResult())) {
            throw new BizException("仅复核通过的市级项目可上报省厅");
        }
        String tier = resolveTier(assignment);
        if (!TIER_CITY.equals(tier)) {
            throw new BizException("省厅层级项目无需上报省厅");
        }
        if (BizProjectAssignment.FLOW_PROVINCE_REPORTED.equals(assignment.getFlowStatus())
                && runProject.getId().equals(assignment.getFlowRunProjectId())) {
            throw new BizException("该项目已上报省厅，请勿重复操作");
        }
        return apply(assignment, runProject.getId(), tier, TIER_PROVINCE,
                BizProjectFlowLog.ACTION_REPORT_PROVINCE,
                BizProjectAssignment.FLOW_PROVINCE_REPORTED, trimComment(request), LocalDateTime.now(), false,
                REPORT_ALLOWED_STATUS);
    }

    @Override
    @Transactional
    public ReviewFlowResultVO completeProvinceReview(FlowActionRequest request) {
        BizProjectAssignment assignment = requireManualAssignment(request);
        BizTaskRunProject runProject = requireLatestDoneReview(request);
        if (!BizTaskRunProject.RESULT_PASS.equals(runProject.getReviewResult())) {
            throw new BizException("仅复核通过的省厅项目可标记审核完成");
        }
        String tier = resolveTier(assignment);
        if (!TIER_PROVINCE.equals(tier)) {
            throw new BizException("市级项目通过后应上报省厅，不能直接标记省厅审核完成");
        }
        if (BizProjectAssignment.FLOW_REVIEW_DONE.equals(assignment.getFlowStatus())
                && runProject.getId().equals(assignment.getFlowRunProjectId())) {
            throw new BizException("该项目已审核完成，请勿重复操作");
        }
        ensureCityReportedToProvince(request.getProjectId());
        return apply(assignment, runProject.getId(), tier, tier,
                BizProjectFlowLog.ACTION_REVIEW_COMPLETE,
                BizProjectAssignment.FLOW_REVIEW_DONE, trimComment(request), LocalDateTime.now(), false,
                PROVINCE_DONE_ALLOWED_STATUS);
    }

    @Override
    @Transactional
    public ReviewFlowResultVO returnProject(FlowActionRequest request) {
        if (request == null || !StringUtils.hasText(request.getComment())) {
            throw new BizException("退回项目必须填写退回原因");
        }
        BizProjectAssignment assignment = requireManualAssignment(request);
        BizTaskRunProject runProject = requireLatestDoneReview(request);
        String result = runProject.getReviewResult();
        if (BizTaskRunProject.RESULT_PASS.equals(result)) {
            throw new BizException("复核通过的项目不能退回");
        }
        String tier = resolveTier(assignment);
        String target = TIER_PROVINCE.equals(tier)
                ? BizProjectAssignment.TARGET_CITY
                : BizProjectAssignment.TARGET_COUNTY;
        String action = TIER_PROVINCE.equals(tier)
                ? BizProjectFlowLog.ACTION_RETURN_CITY
                : BizProjectFlowLog.ACTION_RETURN_COUNTY;
        if (BizProjectAssignment.FLOW_RETURNED.equals(assignment.getFlowStatus())
                && runProject.getId().equals(assignment.getFlowRunProjectId())) {
            throw new BizException("该项目已退回，请勿重复操作");
        }
        return apply(assignment, runProject.getId(), tier, target, action,
                BizProjectAssignment.FLOW_RETURNED, trimComment(request), LocalDateTime.now(), true,
                RETURN_ALLOWED_STATUS);
    }

    private ReviewFlowResultVO apply(BizProjectAssignment assignment, Long runProjectId,
                                     String fromTier, String toTier, String action,
                                     String flowStatus, String comment,
                                     LocalDateTime now, boolean returned,
                                     Set<String> allowedStatuses) {
        LoginUser operator = CurrentUserHolder.get();
        LambdaUpdateWrapper<BizProjectAssignment> update = new LambdaUpdateWrapper<BizProjectAssignment>()
                .eq(BizProjectAssignment::getId, assignment.getId())
                .in(BizProjectAssignment::getFlowStatus, allowedStatuses)
                // 同一轮次已迁移到目标状态时由幂等判断提前返回；并发请求在此条件上只有一个更新成功。
                .and(wrapper -> wrapper
                        .ne(BizProjectAssignment::getFlowStatus, flowStatus)
                        .or().ne(BizProjectAssignment::getFlowRunProjectId, runProjectId)
                        .or().isNull(BizProjectAssignment::getFlowRunProjectId))
                .set(BizProjectAssignment::getFlowStatus, flowStatus)
                .set(BizProjectAssignment::getFlowRunProjectId, runProjectId)
                .set(BizProjectAssignment::getFlowRemark, comment)
                .set(BizProjectAssignment::getUpdateTime, now);

        if (BizProjectAssignment.FLOW_PROVINCE_REPORTED.equals(flowStatus)) {
            update.set(BizProjectAssignment::getReportedAt, now)
                    .set(BizProjectAssignment::getReturnedAt, null)
                    .set(BizProjectAssignment::getReturnTarget, null)
                    .set(BizProjectAssignment::getFinishedAt, null);
        } else if (BizProjectAssignment.FLOW_RETURNED.equals(flowStatus)) {
            update.set(BizProjectAssignment::getReturnedAt, now)
                    .set(BizProjectAssignment::getReturnTarget, toTier)
                    .set(BizProjectAssignment::getFinishedAt, null);
        } else if (BizProjectAssignment.FLOW_REVIEW_DONE.equals(flowStatus)) {
            update.set(BizProjectAssignment::getFinishedAt, now);
        }
        int changed = assignmentMapper.update(null, update);
        if (changed == 0) {
            throw new BizException("流转状态已变更或请求正在处理，请刷新后重试");
        }

        BizProjectFlowLog log = new BizProjectFlowLog();
        log.setTaskId(assignment.getTaskId());
        log.setProjectId(assignment.getProjectId());
        log.setAction(action);
        log.setFromTier(fromTier);
        log.setToTier(toTier);
        log.setRegionCode(assignment.getRegionCode());
        log.setRegionName(assignment.getRegionName());
        log.setComment(comment);
        if (operator != null) {
            log.setOperatorId(operator.getUserId());
            log.setOperatorName(operator.getRealName());
        }
        flowLogMapper.insert(log);

        return buildResult(assignment, runProjectId, fromTier, toTier, action,
                flowStatus, comment, returned);
    }

    private boolean isSameTransition(BizProjectAssignment assignment, Long runProjectId,
                                     String targetStatus) {
        return Objects.equals(assignment.getFlowRunProjectId(), runProjectId)
                && targetStatus.equals(assignment.getFlowStatus());
    }

    private ReviewFlowResultVO buildResult(BizProjectAssignment assignment, Long runProjectId,
                                            String fromTier, String toTier, String action,
                                            String flowStatus, String comment, boolean returned) {
        ReviewFlowResultVO result = new ReviewFlowResultVO();
        result.setTaskId(assignment.getTaskId());
        result.setProjectId(assignment.getProjectId());
        result.setRunProjectId(runProjectId);
        result.setAuditTier(fromTier);
        result.setFromTier(fromTier);
        result.setToTier(toTier);
        result.setAction(action);
        result.setFlowStatus(flowStatus);
        result.setReturnTarget(returned ? toTier : null);
        result.setComment(comment);
        return result;
    }

    private void ensureCityReportedToProvince(Long projectId) {
        BizProjectFlowLog latestReport = flowLogMapper.selectOne(
                new LambdaQueryWrapper<BizProjectFlowLog>()
                        .eq(BizProjectFlowLog::getProjectId, projectId)
                        .eq(BizProjectFlowLog::getAction, BizProjectFlowLog.ACTION_REPORT_PROVINCE)
                        .orderByDesc(BizProjectFlowLog::getId)
                        .last("LIMIT 1"));
        if (latestReport == null) {
            throw new BizException("市级尚未上报省厅，不能完成省级审核");
        }
        BizProjectFlowLog latestCityReturn = flowLogMapper.selectOne(
                new LambdaQueryWrapper<BizProjectFlowLog>()
                        .eq(BizProjectFlowLog::getProjectId, projectId)
                        .eq(BizProjectFlowLog::getAction, BizProjectFlowLog.ACTION_RETURN_CITY)
                        .orderByDesc(BizProjectFlowLog::getId)
                        .last("LIMIT 1"));
        if (latestCityReturn != null && latestCityReturn.getId() > latestReport.getId()) {
            throw new BizException("省厅已退回地市，需地市重新复核并上报后再完成省级审核");
        }
    }

    private BizProjectAssignment requireManualAssignment(FlowActionRequest request) {
        if (request == null || request.getTaskId() == null || request.getProjectId() == null) {
            throw new BizException("流转参数不完整");
        }
        List<Long> projectIds = taskProjectMapper.selectProjectIds(request.getTaskId());
        if (projectIds == null || !projectIds.contains(request.getProjectId())) {
            throw new BizException("项目不在当前任务清单中");
        }
        BizProjectAssignment assignment = findAssignment(request.getTaskId(), request.getProjectId());
        if (assignment == null) {
            throw new BizException("项目尚未分配审核人，不能执行流转");
        }
        ensureCanOperate(assignment);
        return assignment;
    }

    private BizTaskRunProject requireLatestDoneReview(FlowActionRequest request) {
        BizTaskRunProject latest = runProjectMapper.selectOne(
                new LambdaQueryWrapper<BizTaskRunProject>()
                        .eq(BizTaskRunProject::getTaskId, request.getTaskId())
                        .eq(BizTaskRunProject::getProjectId, request.getProjectId())
                        .orderByDesc(BizTaskRunProject::getId)
                        .last("LIMIT 1"));
        if (latest == null || !BizTaskRunProject.REVIEW_DONE.equals(latest.getReviewStatus())) {
            throw new BizException("请先完成人工复核，再执行流转");
        }
        return latest;
    }

    private void ensureCanOperate(BizProjectAssignment assignment) {
        LoginUser user = CurrentUserHolder.get();
        if (user == null || user.getUserId() == null) {
            throw new BizException("登录状态已失效");
        }
        Set<String> roles = user.getRoles() == null ? Set.of() : Set.copyOf(user.getRoles());
        boolean reviewer = roles.stream().anyMatch(REVIEWER_ROLES::contains);
        boolean admin = roles.stream().anyMatch(ADMIN_ROLES::contains);
        if (reviewer && !admin && !user.getUserId().equals(assignment.getAssigneeId())) {
            throw new BizException("该项目未分配给当前审核账号");
        }
    }

    private BizProjectAssignment findAssignment(Long taskId, Long projectId) {
        return assignmentMapper.selectOne(new LambdaQueryWrapper<BizProjectAssignment>()
                .eq(BizProjectAssignment::getTaskId, taskId)
                .eq(BizProjectAssignment::getProjectId, projectId)
                .last("LIMIT 1"));
    }

    private String resolveTier(BizProjectAssignment assignment) {
        if (StringUtils.hasText(assignment.getAuditTier())) {
            return TIER_PROVINCE.equalsIgnoreCase(assignment.getAuditTier())
                    ? TIER_PROVINCE : TIER_CITY;
        }
        BizTask task = taskMapper.selectById(assignment.getTaskId());
        if (task == null || !StringUtils.hasText(task.getConfigJson())) {
            return TIER_CITY;
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(task.getConfigJson());
            return TIER_PROVINCE.equalsIgnoreCase(node.path("auditTier").asText(TIER_CITY))
                    ? TIER_PROVINCE : TIER_CITY;
        } catch (Exception ignored) {
            return TIER_CITY;
        }
    }

    private String trimComment(FlowActionRequest request) {
        String comment = trimToNull(request.getComment());
        if (comment != null && comment.length() > 500) {
            throw new BizException("流转意见不能超过 500 字");
        }
        return comment;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
