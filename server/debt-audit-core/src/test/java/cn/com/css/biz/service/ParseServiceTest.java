package cn.com.css.biz.service;

import cn.com.css.biz.ai.component.DocumentParseClient;
import cn.com.css.biz.dto.DocClassifyVO;
import cn.com.css.biz.dto.DocumentParseResult;
import cn.com.css.biz.dto.ParseCreateRequest;
import cn.com.css.biz.dto.ParseStatsVO;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizParseLog;
import cn.com.css.biz.entity.BizParseTask;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.mapper.BizParseLogMapper;
import cn.com.css.biz.mapper.BizParseTaskMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.queue.impl.ResourceQueueServiceImpl;
import cn.com.css.biz.service.impl.ParseServiceImpl;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class ParseServiceTest {

    @Mock
    private BizParseTaskMapper parseTaskMapper;
    @Mock
    private BizParseLogMapper parseLogMapper;
    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private DocClassifyService docClassifyService;
    @Mock
    private DocumentParseClient parseClient;
    @Mock
    private KbService kbService;

    private ParseService service;

    @BeforeEach
    void setUp() {
        service = new ParseServiceImpl(parseTaskMapper, parseLogMapper, projectMapper, docClassifyService, parseClient,
                kbService, new ResourceQueueServiceImpl(org.mockito.Mockito.mock(
                cn.com.css.system.mapper.SysParamMapper.class)));
    }

    @Test
    @DisplayName("解析概览统计成功率、平均耗时与印章数")
    void shouldComputeStats() {
        BizParseTask success1 = task(BizParseTask.STATUS_SUCCESS, 20000, 2);
        BizParseTask success2 = task(BizParseTask.STATUS_SUCCESS, 10000, 1);
        BizParseTask failed = task(BizParseTask.STATUS_FAILED, 0, 0);
        BizParseTask running = task(BizParseTask.STATUS_PARSING, 0, 0);
        when(parseTaskMapper.selectList(any(Wrapper.class)))
                .thenReturn(List.of(success1, success2, failed, running));

        ParseStatsVO stats = service.stats();

        assertThat(stats.getTotal()).isEqualTo(4);
        assertThat(stats.getSuccess()).isEqualTo(2);
        assertThat(stats.getFailed()).isEqualTo(1);
        assertThat(stats.getRunning()).isEqualTo(1);
        assertThat(stats.getSuccessRate()).isEqualTo(0.5);
        assertThat(stats.getAvgElapsedMs()).isEqualTo(15000);
        assertThat(stats.getStampTotal()).isEqualTo(3);
    }

    @Test
    @DisplayName("提交解析任务写入待解析状态与提交日志")
    void shouldCreateParseTask() {
        BizProject project = new BizProject();
        project.setId(1L);
        project.setProjectName("城东产业园区基础设施建设项目");
        when(projectMapper.selectById(1L)).thenReturn(project);

        ParseCreateRequest request = new ParseCreateRequest();
        request.setProjectId(1L);
        request.setFileName("财务评估报告.pdf");

        BizParseTask created = service.create(request);

        assertThat(created.getStatus()).isEqualTo(BizParseTask.STATUS_PENDING);
        assertThat(created.getParseRoute()).isEqualTo("TEXT_LAYER");
        assertThat(created.getFileType()).isEqualTo("PDF");
        verify(parseTaskMapper).insert(created);
        verify(parseLogMapper).insert(any(BizParseLog.class));
    }

    @Test
    @DisplayName("失败任务重试后解析成功并累加重试次数")
    void shouldRetryFailedTaskToSuccess() {
        BizParseTask failed = task(BizParseTask.STATUS_FAILED, 0, 0);
        failed.setId(9L);
        failed.setFileName("用地预审意见（扫描件）.pdf");
        failed.setRetryCount(1);
        when(parseTaskMapper.selectById(9L)).thenReturn(failed);
        DocClassifyVO classify = new DocClassifyVO();
        classify.setDocType("IMPLEMENT_PLAN");
        classify.setDocTypeName("项目实施方案");
        classify.setConfidence(new java.math.BigDecimal("0.8000"));
        classify.setMethod("RULE");
        when(docClassifyService.classify(any(), any())).thenReturn(classify);

        BizParseTask result = service.execute(9L);

        assertThat(result.getStatus()).isEqualTo(BizParseTask.STATUS_SUCCESS);
        assertThat(result.getRetryCount()).isEqualTo(2);
        assertThat(result.getDocType()).isEqualTo("IMPLEMENT_PLAN");
        assertThat(result.getClassifyMethod()).isEqualTo("RULE");
        assertThat(result.getPageCount()).isGreaterThan(0);
        assertThat(result.getConfidence()).isNotNull();
        assertThat(result.getFailReason()).isNull();
    }

    @Test
    @DisplayName("已完成任务再次解析给出业务提示")
    void shouldRejectExecutingFinishedTask() {
        BizParseTask done = task(BizParseTask.STATUS_SUCCESS, 1000, 0);
        done.setId(3L);
        when(parseTaskMapper.selectById(anyLong())).thenReturn(done);

        assertThatThrownBy(() -> service.execute(3L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已解析完成");
    }

    @Test
    @DisplayName("接入解析服务且提供文件地址时走真实解析并映射结果")
    void shouldUseRealParseWhenConfiguredAndHasFile() {
        BizParseTask pending = task(BizParseTask.STATUS_PENDING, 0, 0);
        pending.setId(21L);
        pending.setFileName("项目实施方案.pdf");
        pending.setFileUrl("https://files.example.com/p/impl.pdf");
        when(parseTaskMapper.selectById(21L)).thenReturn(pending);
        when(parseClient.isConfigured()).thenReturn(true);
        DocumentParseResult result = new DocumentParseResult();
        result.setPageCount(42);
        result.setTableCount(8);
        result.setStampCount(1);
        result.setTextLength(58620);
        result.setConfidence(new java.math.BigDecimal("0.97"));
        result.setRawJson("{\"pageCount\":42}");
        when(parseClient.parse(any(), any(), any(), any())).thenReturn(result);
        when(docClassifyService.classify(any(), any())).thenReturn(classify());

        BizParseTask done = service.execute(21L);

        assertThat(done.getStatus()).isEqualTo(BizParseTask.STATUS_SUCCESS);
        assertThat(done.getParseMethod()).isEqualTo(BizParseTask.METHOD_REAL);
        assertThat(done.getPageCount()).isEqualTo(42);
        assertThat(done.getTableCount()).isEqualTo(8);
        assertThat(done.getStampCount()).isEqualTo(1);
        assertThat(done.getTextLength()).isEqualTo(58620);
        assertThat(done.getConfidence()).isEqualByComparingTo("0.9700");
        assertThat(done.getResultJson()).isEqualTo("{\"pageCount\":42}");
    }

    @Test
    @DisplayName("未接入解析服务时降级本地兜底并标注非真实")
    void shouldFallbackWhenNotConfigured() {
        BizParseTask pending = task(BizParseTask.STATUS_PENDING, 0, 0);
        pending.setId(22L);
        pending.setFileName("财务评估报告.pdf");
        when(parseTaskMapper.selectById(22L)).thenReturn(pending);
        when(parseClient.isConfigured()).thenReturn(false);
        when(docClassifyService.classify(any(), any())).thenReturn(classify());

        BizParseTask done = service.execute(22L);

        assertThat(done.getParseMethod()).isEqualTo(BizParseTask.METHOD_LOCAL);
        assertThat(done.getConfidence()).isEqualByComparingTo("0.5000");
        assertThat(done.getPageCount()).isGreaterThan(0);
        assertThat(done.getResultJson()).isNull();
        verify(parseClient, never()).parse(any(), any(), any(), any());
    }

    @Test
    @DisplayName("接入服务但未提供文件地址时降级本地兜底")
    void shouldFallbackWhenConfiguredButNoFile() {
        BizParseTask pending = task(BizParseTask.STATUS_PENDING, 0, 0);
        pending.setId(23L);
        pending.setFileName("法律意见书.pdf");
        when(parseTaskMapper.selectById(23L)).thenReturn(pending);
        when(parseClient.isConfigured()).thenReturn(true);
        when(docClassifyService.classify(any(), any())).thenReturn(classify());

        BizParseTask done = service.execute(23L);

        assertThat(done.getParseMethod()).isEqualTo(BizParseTask.METHOD_LOCAL);
        verify(parseClient, never()).parse(any(), any(), any(), any());
    }

    @Test
    @DisplayName("真实解析服务调用失败时降级本地兜底且不中断")
    void shouldFallbackWhenRealParseThrows() {
        BizParseTask pending = task(BizParseTask.STATUS_PENDING, 0, 0);
        pending.setId(24L);
        pending.setFileName("环评批复.pdf");
        pending.setFileUrl("https://files.example.com/p/eia.pdf");
        when(parseTaskMapper.selectById(24L)).thenReturn(pending);
        when(parseClient.isConfigured()).thenReturn(true);
        when(parseClient.parse(any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("HTTP 500"));
        when(docClassifyService.classify(any(), any())).thenReturn(classify());

        BizParseTask done = service.execute(24L);

        assertThat(done.getStatus()).isEqualTo(BizParseTask.STATUS_SUCCESS);
        assertThat(done.getParseMethod()).isEqualTo(BizParseTask.METHOD_LOCAL);
    }

    @Test
    @DisplayName("真实解析带正文时按任务归属项目回填知识库")
    void shouldBackfillKbAfterRealParse() {
        BizParseTask pending = task(BizParseTask.STATUS_PENDING, 0, 0);
        pending.setId(25L);
        pending.setProjectId(9L);
        pending.setFileName("项目实施方案.pdf");
        pending.setFileUrl("https://files.example.com/p/impl.pdf");
        when(parseTaskMapper.selectById(25L)).thenReturn(pending);
        when(parseClient.isConfigured()).thenReturn(true);
        DocumentParseResult result = new DocumentParseResult();
        result.setPageCount(42);
        result.setText("本项目总建筑面积 12.6 万平方米。");
        when(parseClient.parse(any(), any(), any(), any())).thenReturn(result);
        when(docClassifyService.classify(any(), any())).thenReturn(classify());
        BizKbDoc doc = new BizKbDoc();
        doc.setId(88L);
        doc.setDocName("项目实施方案.pdf");
        doc.setChunkCount(2);
        doc.setSliceSource(KbService.SOURCE_TEXT);
        doc.setIndexMethod(KbService.METHOD_KEYWORD);
        when(kbService.backfillFromParse("项目实施方案.pdf", 42, "本项目总建筑面积 12.6 万平方米。", 9L))
                .thenReturn(doc);

        service.execute(25L);

        verify(kbService).backfillFromParse("项目实施方案.pdf", 42, "本项目总建筑面积 12.6 万平方米。", 9L);
    }

    @Test
    @DisplayName("回填知识库失败不中断解析结果")
    void shouldNotFailParseWhenBackfillFails() {
        BizParseTask pending = task(BizParseTask.STATUS_PENDING, 0, 0);
        pending.setId(26L);
        pending.setFileName("财务评估报告.pdf");
        pending.setFileUrl("https://files.example.com/p/fin.pdf");
        when(parseTaskMapper.selectById(26L)).thenReturn(pending);
        when(parseClient.isConfigured()).thenReturn(true);
        DocumentParseResult result = new DocumentParseResult();
        result.setPageCount(31);
        result.setText("项目本息覆盖倍数为 1.26。");
        when(parseClient.parse(any(), any(), any(), any())).thenReturn(result);
        when(docClassifyService.classify(any(), any())).thenReturn(classify());
        when(kbService.backfillFromParse(any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("片段写入失败"));

        BizParseTask done = service.execute(26L);

        assertThat(done.getStatus()).isEqualTo(BizParseTask.STATUS_SUCCESS);
        assertThat(done.getParseMethod()).isEqualTo(BizParseTask.METHOD_REAL);
    }

    @Test
    @DisplayName("本地兜底无正文时不回填知识库")
    void shouldSkipBackfillWhenLocalFallback() {
        BizParseTask pending = task(BizParseTask.STATUS_PENDING, 0, 0);
        pending.setId(27L);
        pending.setFileName("法律意见书.pdf");
        when(parseTaskMapper.selectById(27L)).thenReturn(pending);
        when(parseClient.isConfigured()).thenReturn(false);
        when(docClassifyService.classify(any(), any())).thenReturn(classify());

        service.execute(27L);

        verify(kbService, never()).backfillFromParse(any(), any(), any(), any());
    }

    private DocClassifyVO classify() {
        DocClassifyVO vo = new DocClassifyVO();
        vo.setDocType("IMPLEMENT_PLAN");
        vo.setDocTypeName("项目实施方案");
        vo.setConfidence(new java.math.BigDecimal("0.8000"));
        vo.setMethod("RULE");
        return vo;
    }

    private BizParseTask task(String status, int elapsed, int stamp) {
        BizParseTask task = new BizParseTask();
        task.setStatus(status);
        task.setElapsedMs(elapsed);
        task.setStampCount(stamp);
        return task;
    }
}
