package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.ReportDetailVO;
import cn.com.css.biz.dto.ReviewBatchRequest;
import cn.com.css.biz.dto.ReviewConclusionElemVO;
import cn.com.css.biz.dto.ReviewDetailVO;
import cn.com.css.biz.dto.ReviewFlowResultVO;
import cn.com.css.biz.dto.ReviewItemConfirmRequest;
import cn.com.css.biz.dto.ReviewItemVO;
import cn.com.css.biz.dto.ReviewProjectVO;
import cn.com.css.biz.dto.ReviewSubmitRequest;
import cn.com.css.biz.dto.ReviewTaskVO;
import cn.com.css.biz.dto.ReviewTrailVO;
import cn.com.css.biz.entity.BizProjectAssignment;
import cn.com.css.biz.entity.BizRuleConclusionElem;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.entity.BizTaskRunProjectItem;
import cn.com.css.biz.mapper.BizProjectAssignmentMapper;
import cn.com.css.biz.mapper.BizRuleConclusionElemMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectItemMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.AllocFlowService;
import cn.com.css.biz.service.ReportService;
import cn.com.css.biz.service.ReviewService;
import cn.com.css.biz.service.TaskService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReviewServiceImpl implements ReviewService {

    private static final List<String> ITEM_RESULTS = List.of(
            BizTaskRunProject.STATUS_PASS,
            BizTaskRunProject.STATUS_FAIL,
            BizTaskRunProject.STATUS_INSUFFICIENT);

    private static final String ROLE_CITY_REVIEWER = "CITY_REVIEWER";
    private static final String ROLE_PROVINCE_REVIEWER = "PROVINCE_REVIEWER";
    private static final Set<String> ASSIGNMENT_ADMIN_ROLES = Set.of("SYS_ADMIN", "PROVINCE_ASSIGNER");
    private static final String ELEM_STATUS_EFFECTIVE = "EFFECTIVE";
    private static final Set<String> REVIEW_DISPLAY_ELEM_CODES = Set.of("BASIS", "LOC", "HINT", "SUMMARY");

    private final TaskService taskService;
    private final BizTaskRunProjectMapper runProjectMapper;
    private final BizTaskRunProjectItemMapper itemMapper;
    private final ReportService reportService;
    private final BizProjectAssignmentMapper assignmentMapper;
    private final AllocFlowService allocFlowService;
    private final BizRuleConclusionElemMapper conclusionElemMapper;

    @Override
    public List<ReviewTaskVO> tasks() {
        return runProjectMapper.selectReviewTasks(reviewerScopeUserId());
    }

    @Override
    public PageResult<ReviewProjectVO> page(PageQuery query, Long runId, String stage, String result, String keyword) {
        if (runId == null) {
            return PageResult.of(0, List.of());
        }
        Page<ReviewProjectVO> page = new Page<>(query.safePageNum(), query.safePageSize());
        IPage<ReviewProjectVO> rows = runProjectMapper.selectReviewPage(page, runId, stage, result,
                keyword, reviewerScopeUserId());
        return PageResult.of(rows.getTotal(), rows.getRecords());
    }

    @Override
    public ReviewDetailVO detail(Long runProjectId) {
        BizTaskRunProject row = requireRow(runProjectId);
        ReviewProjectVO project = runProjectMapper.selectReviewProject(runProjectId);
        if (project == null) {
            throw new BizException("复核项目不存在");
        }
        List<BizTaskRunProjectItem> items = itemMapper.selectByRunProject(runProjectId);
        List<BizRuleConclusionElem> displayElems = listDisplayElems();
        Set<String> visibleElemCodes = displayElems.stream()
                .map(BizRuleConclusionElem::getCode)
                .collect(Collectors.toSet());

        ReviewDetailVO detail = new ReviewDetailVO();
        detail.setProject(project);
        detail.setConclusionElems(displayElems.stream().map(this::toElemVO).toList());
        detail.setItems(items.stream().map(item -> toVO(item, visibleElemCodes)).toList());
        detail.setTrail(buildTrail(project, items));
        return detail;
    }

    @Override
    public ReportDetailVO reportDetail(Long runProjectId) {
        requireRow(runProjectId);
        return reportService.detailByRunProjectId(runProjectId);
    }

    @Transactional
    @Override
    public ReviewDetailVO confirmItem(Long runProjectId, Long itemId, ReviewItemConfirmRequest request) {
        BizTaskRunProject row = requireRow(runProjectId);
        ensureReviewable(row);
        if (request == null || !ITEM_RESULTS.contains(request.getResult())) {
            throw new BizException("请选择审核项确认结论");
        }
        BizTaskRunProjectItem item = itemMapper.selectById(itemId);
        if (item == null || !runProjectId.equals(item.getRunProjectId())) {
            throw new BizException("审核项不存在");
        }
        LoginUser user = CurrentUserHolder.get();
        item.setConfirmed(1);
        item.setConfirmResult(request.getResult());
        item.setConfirmOpinion(trimToNull(request.getOpinion()));
        item.setConfirmBy(displayName(user));
        item.setConfirmTime(LocalDateTime.now());
        itemMapper.updateById(item);

        List<BizTaskRunProjectItem> items = itemMapper.selectByRunProject(runProjectId);
        int confirmed = countConfirmed(items);
        BizTaskRunProject update = new BizTaskRunProject();
        update.setConfirmedCount(confirmed);
        update.setReviewStatus(BizTaskRunProject.REVIEW_DOING);
        update.setReviewerId(user.getUserId());
        update.setReviewerName(displayName(user));
        int changed = runProjectMapper.update(update, new LambdaUpdateWrapper<BizTaskRunProject>()
                .eq(BizTaskRunProject::getId, row.getId())
                .ne(BizTaskRunProject::getReviewStatus, BizTaskRunProject.REVIEW_DONE));
        if (changed == 0) {
            throw new BizException("复核已提交或状态已变更，请刷新后重试");
        }
        return detail(runProjectId);
    }

    @Transactional
    @Override
    public ReviewFlowResultVO submit(Long runProjectId, ReviewSubmitRequest request) {
        BizTaskRunProject row = requireRow(runProjectId);
        ensureReviewable(row);
        return finish(row, request == null ? null : request.getResult(),
                request == null ? null : request.getOpinion(), false);
    }

    @Transactional
    @Override
    public int batch(ReviewBatchRequest request) {
        if (request == null || request.getItems() == null || request.getItems().isEmpty()) {
            throw new BizException("请先勾选需要复核的项目");
        }
        int updated = 0;
        for (ReviewBatchRequest.Item item : request.getItems()) {
            BizTaskRunProject row = requireRow(item.getRunProjectId());
                if (BizTaskRunProject.REVIEW_DONE.equals(row.getReviewStatus())) {
                continue;
            }
            String opinion = trimToNull(item.getOpinion()) != null ? item.getOpinion() : request.getOpinion();
            finish(row, item.getResult(), opinion, true);
            updated++;
        }
        return updated;
    }

    private ReviewFlowResultVO finish(BizTaskRunProject row, String result, String opinion,
                                      boolean autoConfirm) {
        List<BizTaskRunProjectItem> items = itemMapper.selectByRunProject(row.getId());
        if (!autoConfirm && items.stream().anyMatch(item -> !Integer.valueOf(1).equals(item.getConfirmed()))) {
            throw new BizException("请先确认全部审核项后再提交整体结论");
        }
        String finalResult = normalizeResult(result, row.getStatus());
        String finalOpinion = trimToNull(opinion);
        if (!BizTaskRunProject.RESULT_PASS.equals(finalResult) && finalOpinion == null) {
            throw new BizException("退回补正项目必须录入复核意见/退回原因");
        }
        LoginUser user = CurrentUserHolder.get();
        String name = displayName(user);
        LocalDateTime now = LocalDateTime.now();
        for (BizTaskRunProjectItem item : items) {
            if (Integer.valueOf(1).equals(item.getConfirmed())) {
                continue;
            }
            item.setConfirmed(1);
            item.setConfirmResult(item.getConclusion());
            item.setConfirmOpinion(finalOpinion == null ? "同意 AI 结论，保留当前结论。" : finalOpinion);
            item.setConfirmBy(name);
            item.setConfirmTime(now);
            itemMapper.updateById(item);
        }

        BizTaskRunProject update = new BizTaskRunProject();
        update.setReviewStatus(BizTaskRunProject.REVIEW_DONE);
        update.setReviewResult(finalResult);
        update.setReviewOpinion(finalOpinion);
        update.setConfirmedCount(items.size());
        update.setReviewerId(user.getUserId());
        update.setReviewerName(name);
        update.setReviewTime(now);
        int changed = runProjectMapper.update(update, new LambdaUpdateWrapper<BizTaskRunProject>()
                .eq(BizTaskRunProject::getId, row.getId())
                .ne(BizTaskRunProject::getReviewStatus, BizTaskRunProject.REVIEW_DONE));
        if (changed == 0) {
            throw new BizException("该项目已完成复核，请勿重复提交");
        }
        // 复核提交后自动生成终稿并锁定签章
        reportService.generateFinal(row.getId());
        return allocFlowService.onReviewCompleted(row, finalResult, finalOpinion, user);
    }

    private String normalizeResult(String result, String auditStatus) {
        if (BizTaskRunProject.RESULT_PASS.equals(result)
                || BizTaskRunProject.RESULT_FAIL.equals(result)
                || BizTaskRunProject.RESULT_INSUFFICIENT.equals(result)) {
            return result;
        }
        if (result == null || result.isBlank()) {
            if (BizTaskRunProject.STATUS_PASS.equals(auditStatus)) {
                return BizTaskRunProject.RESULT_PASS;
            }
            if (BizTaskRunProject.STATUS_INSUFFICIENT.equals(auditStatus)) {
                return BizTaskRunProject.RESULT_INSUFFICIENT;
            }
            return BizTaskRunProject.RESULT_FAIL;
        }
        throw new BizException("项目整体结论不合法");
    }

    private void ensureReviewable(BizTaskRunProject row) {
        if (BizTaskRunProject.REVIEW_DONE.equals(row.getReviewStatus())) {
            throw new BizException("已复核项目为只读留痕档案，不可修改");
        }
    }

    private BizTaskRunProject requireRow(Long runProjectId) {
        BizTaskRunProject row = runProjectMapper.selectById(runProjectId);
        if (row == null) {
            throw new BizException("复核项目不存在");
        }
        if (isAssignmentReviewer(CurrentUserHolder.get())) {
            ensureAssignedToCurrentUser(row);
            return row;
        }
        taskService.requireAccessible(row.getTaskId());
        return row;
    }

    private Long reviewerScopeUserId() {
        LoginUser user = CurrentUserHolder.get();
        if (!isAssignmentReviewer(user)) {
            return null;
        }
        return user.getUserId();
    }

    private boolean isAssignmentReviewer(LoginUser user) {
        if (user == null || user.getUserId() == null || user.getRoles() == null) {
            return false;
        }
        if (user.getRoles().stream().anyMatch(ASSIGNMENT_ADMIN_ROLES::contains)) {
            return false;
        }
        return user.getRoles().contains(ROLE_CITY_REVIEWER)
                || user.getRoles().contains(ROLE_PROVINCE_REVIEWER);
    }

    private void ensureAssignedToCurrentUser(BizTaskRunProject row) {
        Long userId = reviewerScopeUserId();
        if (userId == null) {
            return;
        }
        Long count = assignmentMapper.selectCount(new LambdaQueryWrapper<BizProjectAssignment>()
                .eq(BizProjectAssignment::getTaskId, row.getTaskId())
                .eq(BizProjectAssignment::getProjectId, row.getProjectId())
                .eq(BizProjectAssignment::getAssigneeId, userId));
        if (count == null || count == 0) {
            throw new BizException("该项目未分配给当前审核账号");
        }
    }

    private int countConfirmed(List<BizTaskRunProjectItem> items) {
        return (int) items.stream().filter(item -> Integer.valueOf(1).equals(item.getConfirmed())).count();
    }

    private List<BizRuleConclusionElem> listDisplayElems() {
        return conclusionElemMapper.selectList(new LambdaQueryWrapper<BizRuleConclusionElem>()
                .eq(BizRuleConclusionElem::getScope, BizRuleConclusionElem.SCOPE_ITEM)
                .in(BizRuleConclusionElem::getCode, REVIEW_DISPLAY_ELEM_CODES)
                .eq(BizRuleConclusionElem::getShowFlag, 1)
                .eq(BizRuleConclusionElem::getStatus, ELEM_STATUS_EFFECTIVE)
                .orderByAsc(BizRuleConclusionElem::getSortNo)
                .orderByAsc(BizRuleConclusionElem::getId));
    }

    private ReviewConclusionElemVO toElemVO(BizRuleConclusionElem elem) {
        ReviewConclusionElemVO vo = new ReviewConclusionElemVO();
        vo.setCode(elem.getCode());
        vo.setName(elem.getName());
        vo.setElemType(elem.getElemType());
        return vo;
    }

    private ReviewItemVO toVO(BizTaskRunProjectItem item, Set<String> visibleElemCodes) {
        ReviewItemVO vo = new ReviewItemVO();
        vo.setId(item.getId());
        vo.setDim(item.getDim());
        vo.setRuleCode(item.getRuleCode());
        vo.setRuleDesc(item.getRuleDesc());
        vo.setRiskLevel(item.getRiskLevel());
        vo.setConclusion(item.getConclusion());
        vo.setBasis(visibleElemCodes.contains("BASIS") ? item.getBasis() : null);
        vo.setHint(visibleElemCodes.contains("HINT") ? item.getHint() : null);
        vo.setSummary(visibleElemCodes.contains("SUMMARY") ? item.getSummary() : null);
        boolean locationVisible = visibleElemCodes.contains("LOC");
        vo.setLocationFile(locationVisible ? item.getLocationFile() : null);
        vo.setLocationField(locationVisible ? item.getLocationField() : null);
        vo.setConfirmResult(item.getConfirmResult());
        vo.setConfirmOpinion(item.getConfirmOpinion());
        vo.setConfirmed(Integer.valueOf(1).equals(item.getConfirmed()));
        vo.setConfirmBy(item.getConfirmBy());
        vo.setConfirmTime(item.getConfirmTime());
        vo.setSort(item.getSort());
        return vo;
    }

    private List<ReviewTrailVO> buildTrail(ReviewProjectVO project, List<BizTaskRunProjectItem> items) {
        List<ReviewTrailVO> trail = new ArrayList<>();
        LocalDateTime aiTime = project.getEndTime() == null ? project.getReviewTime() : project.getEndTime();
        trail.add(new ReviewTrailVO(aiTime,
                "AI 辅审完成：共 " + items.size() + " 个审核项，待人工逐项确认"));
        for (BizTaskRunProjectItem item : items) {
            if (Integer.valueOf(1).equals(item.getConfirmed())) {
                trail.add(new ReviewTrailVO(item.getConfirmTime(),
                        "人工确认审核项「" + item.getDim() + "」"
                                + (trimToNull(item.getConfirmOpinion()) == null ? "" : "（" + item.getConfirmOpinion() + "）")));
            }
        }
        if (project.getReviewResult() != null) {
            trail.add(new ReviewTrailVO(project.getReviewTime(),
                    "提交项目整体结论并归档" + (trimToNull(project.getReviewOpinion()) == null ? "" : "（" + project.getReviewOpinion() + "）")));
        }
        trail.sort(Comparator.comparing(ReviewTrailVO::getTime, Comparator.nullsLast(Comparator.naturalOrder())));
        return trail;
    }

    private String displayName(LoginUser user) {
        if (user == null) {
            return "系统";
        }
        return user.getRealName() == null || user.getRealName().isBlank()
                ? user.getUsername() : user.getRealName();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
