package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ReportDetailVO;
import cn.com.css.biz.dto.ReportVO;
import cn.com.css.biz.dto.ReviewBatchRequest;
import cn.com.css.biz.dto.ReviewDetailVO;
import cn.com.css.biz.dto.ReviewFlowResultVO;
import cn.com.css.biz.dto.ReviewItemConfirmRequest;
import cn.com.css.biz.dto.ReviewItemVO;
import cn.com.css.biz.dto.ReviewProjectVO;
import cn.com.css.biz.dto.ReviewSubmitRequest;
import cn.com.css.biz.dto.ReviewTaskVO;
import cn.com.css.biz.service.ReviewService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewControllerTest {

    @Mock
    private ReviewService reviewService;

    private ReviewController controller;

    @BeforeEach
    void setUp() {
        controller = new ReviewController(reviewService);
    }

    @Test
    @DisplayName("复核任务下拉返回最新一轮复核进度")
    void shouldReturnTasks() {
        ReviewTaskVO task = new ReviewTaskVO();
        task.setTaskId(2L);
        task.setRunId(7L);
        when(reviewService.tasks()).thenReturn(List.of(task));

        Result<List<ReviewTaskVO>> result = controller.tasks();

        assertThat(result.getCode()).isZero();
        assertThat(result.getData()).singleElement()
                .satisfies(vo -> assertThat(vo.getRunId()).isEqualTo(7L));
    }

    @Test
    @DisplayName("复核项目清单透传筛选条件")
    void shouldPassFiltersToPage() {
        PageQuery query = new PageQuery();
        ReviewProjectVO row = new ReviewProjectVO();
        row.setRunProjectId(31L);
        when(reviewService.page(query, 7L, "PENDING", "PASS", "城东"))
                .thenReturn(PageResult.of(1, List.of(row)));

        Result<PageResult<ReviewProjectVO>> result = controller.page(query, 7L, "PENDING", "PASS", "城东");

        assertThat(result.getData().getTotal()).isEqualTo(1);
        assertThat(result.getData().getRecords())
                .extracting(ReviewProjectVO::getRunProjectId).containsExactly(31L);
        verify(reviewService).page(query, 7L, "PENDING", "PASS", "城东");
    }

    @Test
    @DisplayName("复核详情返回项目与审核项")
    void shouldReturnDetail() {
        ReviewDetailVO detail = new ReviewDetailVO();
        ReviewProjectVO project = new ReviewProjectVO();
        project.setProjectName("城东产业园");
        ReviewItemVO item = new ReviewItemVO();
        item.setDim("文本内一致性");
        detail.setProject(project);
        detail.setItems(List.of(item));
        when(reviewService.detail(31L)).thenReturn(detail);

        Result<ReviewDetailVO> result = controller.detail(31L);

        assertThat(result.getData().getProject().getProjectName()).isEqualTo("城东产业园");
        assertThat(result.getData().getItems()).extracting(ReviewItemVO::getDim)
                .containsExactly("文本内一致性");
    }

    @Test
    @DisplayName("复核页报告预览返回复核域报告详情")
    void shouldReturnReportPreview() {
        ReportDetailVO report = new ReportDetailVO();
        ReportVO summary = new ReportVO();
        summary.setId(21L);
        report.setReport(summary);
        report.setContentHtml("<section>审核报告正文</section>");
        when(reviewService.reportDetail(31L)).thenReturn(report);

        Result<ReportDetailVO> result = controller.report(31L);

        assertThat(result.getData().getContentHtml()).contains("审核报告正文");
        verify(reviewService).reportDetail(31L);
    }

    @Test
    @DisplayName("确认审核项返回最新复核详情")
    void shouldConfirmItem() {
        ReviewItemConfirmRequest request = new ReviewItemConfirmRequest();
        request.setResult("PASS");
        when(reviewService.confirmItem(31L, 101L, request)).thenReturn(new ReviewDetailVO());

        Result<ReviewDetailVO> result = controller.confirmItem(31L, 101L, request);

        assertThat(result.getCode()).isZero();
        verify(reviewService).confirmItem(31L, 101L, request);
    }

    @Test
    @DisplayName("提交整体结论调用服务并返回成功")
    void shouldSubmit() {
        ReviewSubmitRequest request = new ReviewSubmitRequest();
        request.setResult("FAIL");
        request.setOpinion("盖章存疑");

        Result<ReviewFlowResultVO> result = controller.submit(31L, request);

        assertThat(result.getCode()).isZero();
        verify(reviewService).submit(31L, request);
    }

    @Test
    @DisplayName("一键复核返回处理数量")
    void shouldBatch() {
        ReviewBatchRequest request = new ReviewBatchRequest();
        when(reviewService.batch(request)).thenReturn(2);

        Result<Integer> result = controller.batch(request);

        assertThat(result.getData()).isEqualTo(2);
    }

    @Test
    @DisplayName("复核接口按原型要求挂载权限点与审计日志")
    void shouldDeclareAuthoritiesAndAuditLog() throws Exception {
        assertAuthority("tasks", "hasAuthority('review:workbench')");
        assertAuthority("page", "hasAuthority('review:workbench')",
                PageQuery.class, Long.class, String.class, String.class, String.class);
        assertAuthority("detail", "hasAuthority('review:workbench')", Long.class);
        assertAuthority("report", "hasAuthority('review:workbench')", Long.class);
        assertAuthority("confirmItem", "hasAuthority('review:handle')",
                Long.class, Long.class, ReviewItemConfirmRequest.class);
        assertAuthority("submit", "hasAuthority('review:handle')", Long.class, ReviewSubmitRequest.class);
        assertAuthority("batch", "hasAuthority('review:batch')", ReviewBatchRequest.class);

        Method confirm = ReviewController.class.getMethod("confirmItem", Long.class, Long.class,
                ReviewItemConfirmRequest.class);
        assertThat(confirm.getAnnotation(AuditLog.class).module()).isEqualTo("人工复核");
        assertThat(confirm.getAnnotation(AuditLog.class).action()).isEqualTo("确认审核项");

        Method submit = ReviewController.class.getMethod("submit", Long.class, ReviewSubmitRequest.class);
        assertThat(submit.getAnnotation(AuditLog.class).action()).isEqualTo("提交复核结论");

        Method batch = ReviewController.class.getMethod("batch", ReviewBatchRequest.class);
        assertThat(batch.getAnnotation(AuditLog.class).action()).isEqualTo("一键复核");
    }

    private void assertAuthority(String methodName, String expression, Class<?>... parameterTypes)
            throws Exception {
        Method method = ReviewController.class.getMethod(methodName, parameterTypes);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);
        assertThat(preAuthorize).as(methodName).isNotNull();
        assertThat(preAuthorize.value()).isEqualTo(expression);
    }
}
