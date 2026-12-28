package cn.com.css.biz.service;

import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.ReportDetailVO;
import cn.com.css.biz.dto.ReviewBatchRequest;
import cn.com.css.biz.dto.ReviewDetailVO;
import cn.com.css.biz.dto.ReviewItemConfirmRequest;
import cn.com.css.biz.dto.ReviewItemVO;
import cn.com.css.biz.dto.ReviewProjectVO;
import cn.com.css.biz.dto.ReviewSubmitRequest;
import cn.com.css.biz.dto.ReviewTaskVO;
import cn.com.css.biz.entity.BizRuleConclusionElem;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.biz.entity.BizTaskRunProject;
import cn.com.css.biz.entity.BizTaskRunProjectItem;
import cn.com.css.biz.mapper.BizRuleConclusionElemMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectItemMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectMapper;
import cn.com.css.biz.service.impl.ReviewServiceImpl;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock
    private TaskService taskService;
    @Mock
    private BizTaskRunProjectMapper runProjectMapper;
    @Mock
    private BizTaskRunProjectItemMapper itemMapper;
    @Mock
    private ReportService reportService;
    @Mock
    private cn.com.css.biz.mapper.BizProjectAssignmentMapper assignmentMapper;
    @Mock
    private cn.com.css.biz.service.AllocFlowService allocFlowService;
    @Mock
    private BizRuleConclusionElemMapper conclusionElemMapper;

    private ReviewService service;

    @BeforeEach
    void setUp() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, BizTaskRunProject.class);
        TableInfoHelper.initTableInfo(assistant, BizRuleConclusionElem.class);
        lenient().when(runProjectMapper.update(any(BizTaskRunProject.class), any())).thenReturn(1);
        service = new ReviewServiceImpl(taskService, runProjectMapper, itemMapper, reportService,
                assignmentMapper, allocFlowService, conclusionElemMapper);
        LoginUser user = new LoginUser(9L, "auditor", "张复核", 2L, List.of("AUDIT_ADMIN"), List.of());
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("复核任务下拉直接返回最新一轮的复核进度")
    void shouldReturnTasks() {
        ReviewTaskVO task = new ReviewTaskVO();
        task.setTaskId(2L);
        task.setRunId(7L);
        when(runProjectMapper.selectReviewTasks(null)).thenReturn(List.of(task));

        List<ReviewTaskVO> tasks = service.tasks();

        assertThat(tasks).singleElement().satisfies(vo -> assertThat(vo.getRunId()).isEqualTo(7L));
    }

    @Test
    @DisplayName("未指定轮次时项目清单返回空结果且不查库")
    void shouldReturnEmptyWhenRunIdMissing() {
        PageResult<ReviewProjectVO> result = service.page(new PageQuery(), null, null, null, null);

        assertThat(result.getTotal()).isZero();
        assertThat(result.getRecords()).isEmpty();
        verify(runProjectMapper, never()).selectReviewPage(any(), anyLong(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("项目清单按轮次与阶段分页返回")
    void shouldPageProjects() {
        ReviewProjectVO row = new ReviewProjectVO();
        row.setRunProjectId(31L);
        row.setReviewStatus(BizTaskRunProject.REVIEW_PENDING);
        Page<ReviewProjectVO> page = new Page<>(1, 10);
        page.setTotal(1);
        page.setRecords(List.of(row));
        when(runProjectMapper.selectReviewPage(any(), eq(7L), eq("PENDING"), eq("PASS"), eq("城东"), isNull()))
                .thenReturn(page);

        PageResult<ReviewProjectVO> result = service.page(new PageQuery(), 7L, "PENDING", "PASS", "城东");

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords()).singleElement()
                .satisfies(vo -> assertThat(vo.getRunProjectId()).isEqualTo(31L));
    }

    @Test
    @DisplayName("复核详情返回项目、审核项与操作留痕")
    void shouldReturnDetail() {
        BizTaskRunProject row = rowOf(31L, 2L, "FAIL", BizTaskRunProject.REVIEW_PENDING);
        when(runProjectMapper.selectById(31L)).thenReturn(row);
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        ReviewProjectVO project = new ReviewProjectVO();
        project.setRunProjectId(31L);
        project.setProjectName("城东产业园");
        when(runProjectMapper.selectReviewProject(31L)).thenReturn(project);
        when(itemMapper.selectByRunProject(31L)).thenReturn(List.of(itemOf(1L, 31L, "PASS", 0)));

        ReviewDetailVO detail = service.detail(31L);

        assertThat(detail.getProject().getProjectName()).isEqualTo("城东产业园");
        assertThat(detail.getItems()).singleElement().satisfies(item -> {
            assertThat(item.getConclusion()).isEqualTo("PASS");
            assertThat(item.getConfirmed()).isFalse();
        });
        assertThat(detail.getTrail()).isNotEmpty();
    }

    @Test
    @DisplayName("复核详情仅下发启用展示的结论要素及其内容")
    void shouldFilterDisabledConclusionElems() {
        BizTaskRunProject row = rowOf(31L, 2L, "FAIL", BizTaskRunProject.REVIEW_PENDING);
        when(runProjectMapper.selectById(31L)).thenReturn(row);
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        ReviewProjectVO project = new ReviewProjectVO();
        project.setRunProjectId(31L);
        when(runProjectMapper.selectReviewProject(31L)).thenReturn(project);

        BizTaskRunProjectItem item = itemOf(1L, 31L, "PASS", 0);
        item.setBasis("判定依据内容");
        item.setLocationFile("方案.pdf");
        item.setLocationField("第 1 页");
        item.setHint("规则提示内容");
        item.setSummary("AI 摘要内容");
        when(itemMapper.selectByRunProject(31L)).thenReturn(List.of(item));
        when(conclusionElemMapper.selectList(any())).thenReturn(List.of(
                conclusionElem("BASIS", "判定依据"),
                conclusionElem("LOC", "问题定位")));

        ReviewDetailVO detail = service.detail(31L);

        assertThat(detail.getConclusionElems())
                .extracting(cn.com.css.biz.dto.ReviewConclusionElemVO::getCode)
                .containsExactly("BASIS", "LOC");
        assertThat(detail.getConclusionElems())
                .extracting(cn.com.css.biz.dto.ReviewConclusionElemVO::getName)
                .containsExactly("判定依据", "问题定位");
        ReviewItemVO itemVO = detail.getItems().get(0);
        assertThat(itemVO.getBasis()).isEqualTo("判定依据内容");
        assertThat(itemVO.getLocationFile()).isEqualTo("方案.pdf");
        assertThat(itemVO.getLocationField()).isEqualTo("第 1 页");
        assertThat(itemVO.getHint()).isNull();
        assertThat(itemVO.getSummary()).isNull();
    }

    @Test
    @DisplayName("报告预览先校验复核项目访问权，再查询报告详情")
    void shouldReturnReportPreviewAfterAccessCheck() {
        BizTaskRunProject row = rowOf(31L, 2L, "FAIL", BizTaskRunProject.REVIEW_PENDING);
        when(runProjectMapper.selectById(31L)).thenReturn(row);
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        ReportDetailVO report = new ReportDetailVO();
        report.setContentHtml("报告正文");
        when(reportService.detailByRunProjectId(31L)).thenReturn(report);

        ReportDetailVO result = service.reportDetail(31L);

        assertThat(result.getContentHtml()).isEqualTo("报告正文");
        verify(taskService).requireAccessible(2L);
        verify(reportService).detailByRunProjectId(31L);
    }

    @Test
    @DisplayName("确认首个审核项后项目进入复核中并更新确认进度")
    void shouldMoveToDoingWhenConfirmItem() {
        BizTaskRunProject row = rowOf(31L, 2L, "FAIL", BizTaskRunProject.REVIEW_PENDING);
        when(runProjectMapper.selectById(31L)).thenReturn(row);
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        BizTaskRunProjectItem item = itemOf(101L, 31L, "FAIL", 0);
        when(itemMapper.selectById(101L)).thenReturn(item);
        when(itemMapper.selectByRunProject(31L)).thenReturn(List.of(item));
        ReviewProjectVO project = new ReviewProjectVO();
        project.setRunProjectId(31L);
        when(runProjectMapper.selectReviewProject(31L)).thenReturn(project);

        ReviewItemConfirmRequest request = new ReviewItemConfirmRequest();
        request.setResult("PASS");
        request.setOpinion("人工核验后调整为通过");
        service.confirmItem(31L, 101L, request);

        ArgumentCaptor<BizTaskRunProjectItem> itemCaptor = ArgumentCaptor.forClass(BizTaskRunProjectItem.class);
        verify(itemMapper).updateById(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getConfirmResult()).isEqualTo("PASS");
        assertThat(itemCaptor.getValue().getConfirmOpinion()).isEqualTo("人工核验后调整为通过");
        assertThat(itemCaptor.getValue().getConfirmBy()).isEqualTo("张复核");

        ArgumentCaptor<BizTaskRunProject> rowCaptor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper).update(rowCaptor.capture(), any());
        assertThat(rowCaptor.getValue().getReviewStatus()).isEqualTo(BizTaskRunProject.REVIEW_DOING);
        assertThat(rowCaptor.getValue().getConfirmedCount()).isEqualTo(1);
        assertThat(rowCaptor.getValue().getReviewerName()).isEqualTo("张复核");
    }

    @Test
    @DisplayName("审核项确认结论不合法时拒绝保存")
    void shouldRejectInvalidItemResult() {
        when(runProjectMapper.selectById(31L))
                .thenReturn(rowOf(31L, 2L, "PASS", BizTaskRunProject.REVIEW_PENDING));
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());

        ReviewItemConfirmRequest request = new ReviewItemConfirmRequest();
        request.setResult("UNKNOWN");

        assertThatThrownBy(() -> service.confirmItem(31L, 101L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请选择审核项确认结论");
        verify(itemMapper, never()).updateById(any(BizTaskRunProjectItem.class));
    }

    @Test
    @DisplayName("已复核项目为只读留痕档案，不允许再次确认")
    void shouldRejectConfirmWhenReviewed() {
        when(runProjectMapper.selectById(31L))
                .thenReturn(rowOf(31L, 2L, "PASS", BizTaskRunProject.REVIEW_DONE));
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());

        ReviewItemConfirmRequest request = new ReviewItemConfirmRequest();
        request.setResult("PASS");

        assertThatThrownBy(() -> service.confirmItem(31L, 101L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("只读留痕");
    }

    @Test
    @DisplayName("审核项未全部确认时不允许提交整体结论")
    void shouldRejectSubmitWhenItemsUnconfirmed() {
        when(runProjectMapper.selectById(31L))
                .thenReturn(rowOf(31L, 2L, "PASS", BizTaskRunProject.REVIEW_DOING));
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        when(itemMapper.selectByRunProject(31L))
                .thenReturn(List.of(itemOf(1L, 31L, "PASS", 1), itemOf(2L, 31L, "PASS", 0)));

        ReviewSubmitRequest request = new ReviewSubmitRequest();
        request.setResult("PASS");

        assertThatThrownBy(() -> service.submit(31L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请先确认全部审核项");
        verify(runProjectMapper, never()).update(any(BizTaskRunProject.class), any());
    }

    @Test
    @DisplayName("不通过项目未填写确认意见时拒绝提交")
    void shouldRejectFailWithoutOpinion() {
        when(runProjectMapper.selectById(31L))
                .thenReturn(rowOf(31L, 2L, "FAIL", BizTaskRunProject.REVIEW_DOING));
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        when(itemMapper.selectByRunProject(31L)).thenReturn(List.of(itemOf(1L, 31L, "PASS", 1)));

        ReviewSubmitRequest request = new ReviewSubmitRequest();
        request.setResult("FAIL");
        request.setOpinion("  ");

        assertThatThrownBy(() -> service.submit(31L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("退回补正项目必须录入");
    }

    @Test
    @DisplayName("提交整体结论后项目归档为已复核并写入复核人")
    void shouldArchiveWhenSubmit() {
        when(runProjectMapper.selectById(31L))
                .thenReturn(rowOf(31L, 2L, "FAIL", BizTaskRunProject.REVIEW_DOING));
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        when(itemMapper.selectByRunProject(31L))
                .thenReturn(List.of(itemOf(1L, 31L, "PASS", 1), itemOf(2L, 31L, "FAIL", 1)));

        ReviewSubmitRequest request = new ReviewSubmitRequest();
        request.setResult("FAIL");
        request.setOpinion("财政部门章为复印件，退回补充材料");
        service.submit(31L, request);

        ArgumentCaptor<BizTaskRunProject> captor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper).update(captor.capture(), any());
        BizTaskRunProject saved = captor.getValue();
        assertThat(saved.getReviewStatus()).isEqualTo(BizTaskRunProject.REVIEW_DONE);
        assertThat(saved.getReviewResult()).isEqualTo("FAIL");
        assertThat(saved.getReviewOpinion()).contains("复印件");
        assertThat(saved.getConfirmedCount()).isEqualTo(2);
        assertThat(saved.getReviewerName()).isEqualTo("张复核");
        assertThat(saved.getReviewTime()).isNotNull();
        verify(allocFlowService).onReviewCompleted(any(), eq("FAIL"),
                eq("财政部门章为复印件，退回补充材料"), any());
    }

    @Test
    @DisplayName("整体复核支持提交依据不足结论")
    void shouldSubmitInsufficientResult() {
        when(runProjectMapper.selectById(31L))
                .thenReturn(rowOf(31L, 2L, "INSUFFICIENT", BizTaskRunProject.REVIEW_DOING));
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        when(itemMapper.selectByRunProject(31L))
                .thenReturn(List.of(itemOf(1L, 31L, "INSUFFICIENT", 1)));

        ReviewSubmitRequest request = new ReviewSubmitRequest();
        request.setResult("INSUFFICIENT");
        request.setOpinion("收益测算依据不足，退回补充");
        service.submit(31L, request);

        ArgumentCaptor<BizTaskRunProject> captor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper).update(captor.capture(), any());
        assertThat(captor.getValue().getReviewResult()).isEqualTo("INSUFFICIENT");
        verify(reportService).generateFinal(31L);
    }

    @Test
    @DisplayName("未显式提交整体结论时依据不足项目兜底为依据不足")
    void shouldFallbackInsufficientResultFromAiConclusion() {
        when(runProjectMapper.selectById(31L))
                .thenReturn(rowOf(31L, 2L, "INSUFFICIENT", BizTaskRunProject.REVIEW_DOING));
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        when(itemMapper.selectByRunProject(31L))
                .thenReturn(List.of(itemOf(1L, 31L, "INSUFFICIENT", 1)));

        ReviewSubmitRequest request = new ReviewSubmitRequest();
        request.setOpinion("收益测算依据不足，退回补充");
        service.submit(31L, request);

        ArgumentCaptor<BizTaskRunProject> captor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper).update(captor.capture(), any());
        assertThat(captor.getValue().getReviewResult()).isEqualTo("INSUFFICIENT");
    }

    @Test
    @DisplayName("一键复核跳过已归档项目并返回提交数量")
    void shouldBatchSubmitAndSkipDone() {
        when(runProjectMapper.selectById(31L))
                .thenReturn(rowOf(31L, 2L, "PASS", BizTaskRunProject.REVIEW_PENDING));
        when(runProjectMapper.selectById(32L))
                .thenReturn(rowOf(32L, 2L, "PASS", BizTaskRunProject.REVIEW_DONE));
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        when(itemMapper.selectByRunProject(31L))
                .thenReturn(List.of(itemOf(1L, 31L, "PASS", 0), itemOf(2L, 31L, "PASS", 0)));

        ReviewBatchRequest.Item first = new ReviewBatchRequest.Item();
        first.setRunProjectId(31L);
        first.setResult("PASS");
        ReviewBatchRequest.Item second = new ReviewBatchRequest.Item();
        second.setRunProjectId(32L);

        ReviewBatchRequest request = new ReviewBatchRequest();
        request.setItems(List.of(first, second));
        request.setOpinion("本次批量复核意见");

        int updated = service.batch(request);

        assertThat(updated).isEqualTo(1);
        ArgumentCaptor<BizTaskRunProject> captor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper, times(1)).update(captor.capture(), any());
        assertThat(captor.getValue().getReviewStatus()).isEqualTo(BizTaskRunProject.REVIEW_DONE);
        assertThat(captor.getValue().getReviewResult()).isEqualTo("PASS");
        assertThat(captor.getValue().getReviewOpinion()).isEqualTo("本次批量复核意见");
        verify(itemMapper, times(2)).updateById(any(BizTaskRunProjectItem.class));
    }

    @Test
    @DisplayName("未勾选项目时一键复核直接提示")
    void shouldRejectBatchWithoutItems() {
        ReviewBatchRequest request = new ReviewBatchRequest();

        assertThatThrownBy(() -> service.batch(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请先勾选需要复核的项目");
    }

    @Test
    @DisplayName("一键复核的不通过项目缺少意见时拒绝提交")
    void shouldRejectBatchFailWithoutOpinion() {
        when(runProjectMapper.selectById(31L))
                .thenReturn(rowOf(31L, 2L, "FAIL", BizTaskRunProject.REVIEW_PENDING));
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        when(itemMapper.selectByRunProject(31L)).thenReturn(List.of(itemOf(1L, 31L, "FAIL", 0)));

        ReviewBatchRequest.Item item = new ReviewBatchRequest.Item();
        item.setRunProjectId(31L);
        item.setResult("FAIL");
        ReviewBatchRequest request = new ReviewBatchRequest();
        request.setItems(List.of(item));

        assertThatThrownBy(() -> service.batch(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("退回补正项目必须录入");
    }

    @Test
    @DisplayName("审核项不属于当前项目时拒绝确认")
    void shouldRejectItemNotBelongToProject() {
        when(runProjectMapper.selectById(31L))
                .thenReturn(rowOf(31L, 2L, "PASS", BizTaskRunProject.REVIEW_PENDING));
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        when(itemMapper.selectById(101L)).thenReturn(itemOf(101L, 99L, "PASS", 0));

        ReviewItemConfirmRequest request = new ReviewItemConfirmRequest();
        request.setResult("PASS");

        assertThatThrownBy(() -> service.confirmItem(31L, 101L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审核项不存在");
        verify(itemMapper, never()).updateById(any(BizTaskRunProjectItem.class));
    }

    @Test
    @DisplayName("并发提交导致条件更新为0行时拒绝重复复核")
    void shouldRejectConcurrentCompletion() {
        BizTaskRunProject row = rowOf(31L, 2L, "PASS", BizTaskRunProject.REVIEW_DOING);
        when(runProjectMapper.selectById(31L)).thenReturn(row);
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        when(itemMapper.selectByRunProject(31L)).thenReturn(List.of(itemOf(1L, 31L, "PASS", 1)));
        when(runProjectMapper.update(any(BizTaskRunProject.class), any())).thenReturn(0);

        ReviewSubmitRequest request = new ReviewSubmitRequest();
        request.setResult("PASS");

        assertThatThrownBy(() -> service.submit(31L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已完成复核");
        verify(reportService, never()).generateFinal(anyLong());
        verify(allocFlowService, never()).onReviewCompleted(any(), any(), any(), any());
    }

    @Test
    @DisplayName("整体结论取值非法时拒绝提交")
    void shouldRejectIllegalSubmitResult() {
        when(runProjectMapper.selectById(31L))
                .thenReturn(rowOf(31L, 2L, "PASS", BizTaskRunProject.REVIEW_DOING));
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        when(itemMapper.selectByRunProject(31L)).thenReturn(List.of(itemOf(1L, 31L, "PASS", 1)));

        ReviewSubmitRequest request = new ReviewSubmitRequest();
        request.setResult("UNKNOWN");

        assertThatThrownBy(() -> service.submit(31L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("项目整体结论不合法");
    }

    @Test
    @DisplayName("批量复核未指定结论时按 AI 结论兜底")
    void shouldDeriveBatchResultFromAiConclusion() {
        when(runProjectMapper.selectById(31L))
                .thenReturn(rowOf(31L, 2L, "FAIL", BizTaskRunProject.REVIEW_PENDING));
        when(taskService.requireAccessible(2L)).thenReturn(new BizTask());
        when(itemMapper.selectByRunProject(31L)).thenReturn(List.of(itemOf(1L, 31L, "FAIL", 0)));

        ReviewBatchRequest.Item item = new ReviewBatchRequest.Item();
        item.setRunProjectId(31L);
        item.setOpinion("材料缺失，退回补充");
        ReviewBatchRequest request = new ReviewBatchRequest();
        request.setItems(List.of(item));

        service.batch(request);

        ArgumentCaptor<BizTaskRunProject> captor = ArgumentCaptor.forClass(BizTaskRunProject.class);
        verify(runProjectMapper).update(captor.capture(), any());
        assertThat(captor.getValue().getReviewResult()).isEqualTo(BizTaskRunProject.RESULT_FAIL);
        assertThat(captor.getValue().getReviewOpinion()).isEqualTo("材料缺失，退回补充");
    }

    private BizTaskRunProject rowOf(Long id, Long taskId, String status, String reviewStatus) {
        BizTaskRunProject row = new BizTaskRunProject();
        row.setId(id);
        row.setTaskId(taskId);
        row.setStatus(status);
        row.setReviewStatus(reviewStatus);
        return row;
    }

    private BizRuleConclusionElem conclusionElem(String code, String name) {
        BizRuleConclusionElem elem = new BizRuleConclusionElem();
        elem.setCode(code);
        elem.setName(name);
        elem.setElemType("TEXT");
        elem.setShowFlag(1);
        elem.setStatus("EFFECTIVE");
        return elem;
    }

    private BizTaskRunProjectItem itemOf(Long id, Long runProjectId, String conclusion, int confirmed) {
        BizTaskRunProjectItem item = new BizTaskRunProjectItem();
        item.setId(id);
        item.setRunProjectId(runProjectId);
        item.setDim("测试审核项" + id);
        item.setRuleCode("R-001");
        item.setConclusion(conclusion);
        item.setConfirmed(confirmed);
        return item;
    }
}
