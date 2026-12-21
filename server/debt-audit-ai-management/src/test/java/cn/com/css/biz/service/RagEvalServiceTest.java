package cn.com.css.biz.service;

import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.dto.RagEvalBoardVO;
import cn.com.css.biz.dto.RagEvalCaseRequest;
import cn.com.css.biz.dto.RagEvalCaseVO;
import cn.com.css.biz.dto.RagEvalCompareVO;
import cn.com.css.biz.dto.RagEvalRunRequest;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.entity.BizRagEvalBatch;
import cn.com.css.biz.entity.BizRagEvalCase;
import cn.com.css.biz.entity.BizRagEvalDetail;
import cn.com.css.biz.mapper.BizKbDocMapper;
import cn.com.css.biz.mapper.BizKbLibMapper;
import cn.com.css.biz.mapper.BizRagEvalBatchMapper;
import cn.com.css.biz.mapper.BizRagEvalCaseMapper;
import cn.com.css.biz.mapper.BizRagEvalDetailMapper;
import cn.com.css.biz.service.impl.RagEvalServiceImpl;
import cn.com.css.common.exception.BizException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class RagEvalServiceTest {

    @Mock
    private BizRagEvalCaseMapper caseMapper;
    @Mock
    private BizRagEvalBatchMapper batchMapper;
    @Mock
    private BizRagEvalDetailMapper detailMapper;
    @Mock
    private BizKbDocMapper docMapper;
    @Mock
    private BizKbLibMapper libMapper;
    @Mock
    private KbService kbService;

    private RagEvalService service;

    @BeforeEach
    void setUp() {
        service = new RagEvalServiceImpl(caseMapper, batchMapper, detailMapper, docMapper, libMapper, kbService);
    }

    @Test
    @DisplayName("命中率与要点召回率按题平均，未命中题记 0")
    void shouldComputeHitRateAndRecall() {
        BizRagEvalCase first = evalCase(1L, "专项债券资金如何管理", "资金管理|专项债券", null, 5);
        BizRagEvalCase second = evalCase(2L, "收益平衡如何测算", "收益平衡", null, 5);
        when(caseMapper.selectList(any())).thenReturn(List.of(first, second));
        when(kbService.search("专项债券资金如何管理", null, 5)).thenReturn(List.of(
                result(10L, "专项债券资金管理办法", "第一章", "专项债券资金管理办法明确了使用范围", 0.91),
                result(11L, "其他制度", "总则", "与本问题无关的条款", 0.32)));
        when(kbService.search("收益平衡如何测算", null, 5)).thenReturn(List.of());

        BizRagEvalBatch batch = service.run(new RagEvalRunRequest(), "张伟");

        assertThat(batch.getCaseTotal()).isEqualTo(2);
        assertThat(batch.getHitCount()).isEqualTo(1);
        assertThat(batch.getMissCount()).isEqualTo(1);
        assertThat(batch.getHitRate()).isEqualByComparingTo("0.5000");
        assertThat(batch.getRecallRate()).isEqualByComparingTo("0.5000");
        assertThat(batch.getCitationAccuracy()).isNull();
        assertThat(batch.getCitationCaseCount()).isZero();
        assertThat(batch.getRetrievalMethod()).isEqualTo("HYBRID");
        assertThat(batch.getAvgLatencyMs()).isGreaterThanOrEqualTo(0);
        assertThat(batch.getBatchNo()).startsWith("RAG-");
        assertThat(batch.getOperator()).isEqualTo("张伟");

        ArgumentCaptor<BizRagEvalDetail> captor = ArgumentCaptor.forClass(BizRagEvalDetail.class);
        verify(detailMapper, times(2)).insert(captor.capture());
        assertThat(captor.getAllValues().get(0).getHit()).isEqualTo(1);
        assertThat(captor.getAllValues().get(0).getHitKeywords()).isEqualTo(2);
        assertThat(captor.getAllValues().get(1).getHit()).isZero();
        assertThat(captor.getAllValues().get(1).getRecallRate()).isEqualByComparingTo("0.0000");
    }

    @Test
    @DisplayName("引用准确率仅统计配置标准出处的题目，按题平均")
    void shouldComputeCitationAccuracyOnExpectedDocOnly() {
        BizRagEvalCase first = evalCase(1L, "资金管理办法条款", "资金", 10L, 5);
        BizRagEvalCase second = evalCase(2L, "收益平衡测算口径", "收益", null, 5);
        when(caseMapper.selectList(any())).thenReturn(List.of(first, second));
        when(kbService.search("资金管理办法条款", null, 5)).thenReturn(List.of(
                result(10L, "资金管理办法", "第一条", "资金应当专款专用", 0.9),
                result(11L, "其他文件", "总则", "资金监管职责另行规定", 0.6)));
        when(kbService.search("收益平衡测算口径", null, 5)).thenReturn(List.of(
                result(12L, "收益测算指引", "测算口径", "收益平衡按覆盖倍数测算", 0.88)));

        BizRagEvalBatch batch = service.run(new RagEvalRunRequest(), "王敏");

        assertThat(batch.getCitationCaseCount()).isEqualTo(1);
        assertThat(batch.getCitationAccuracy()).isEqualByComparingTo("0.5000");
        ArgumentCaptor<BizRagEvalDetail> captor = ArgumentCaptor.forClass(BizRagEvalDetail.class);
        verify(detailMapper, times(2)).insert(captor.capture());
        assertThat(captor.getAllValues().get(0).getCitationOk()).isEqualTo(1);
        assertThat(captor.getAllValues().get(0).getExpectedCited()).isEqualTo(1);
        assertThat(captor.getAllValues().get(1).getCitationOk()).isNull();
    }

    @Test
    @DisplayName("命中标准出处才计命中，非出处结果不算")
    void shouldRequireExpectedDocForHit() {
        BizRagEvalCase item = evalCase(1L, "资金管理办法条款", "资金", 10L, 5);
        when(caseMapper.selectList(any())).thenReturn(List.of(item));
        when(kbService.search("资金管理办法条款", null, 5)).thenReturn(List.of(
                result(11L, "其他文件", "总则", "资金监管职责另行规定", 0.72)));

        BizRagEvalBatch batch = service.run(new RagEvalRunRequest(), "李晨霞");

        assertThat(batch.getHitCount()).isZero();
        assertThat(batch.getHitRate()).isEqualByComparingTo("0.0000");
        assertThat(batch.getCitationAccuracy()).isEqualByComparingTo("0.0000");
        ArgumentCaptor<BizRagEvalDetail> captor = ArgumentCaptor.forClass(BizRagEvalDetail.class);
        verify(detailMapper).insert(captor.capture());
        assertThat(captor.getValue().getCitationOk()).isZero();
        assertThat(captor.getValue().getExpectedCited()).isZero();
    }

    @Test
    @DisplayName("按检索范围过滤题目，全局题目始终参与")
    void shouldFilterCasesByLib() {
        BizRagEvalCase global = evalCase(1L, "全局问题", "要点", null, 5);
        BizRagEvalCase other = evalCase(2L, "其他库问题", "要点", null, 5);
        other.setLibId(9L);
        when(caseMapper.selectList(any())).thenReturn(List.of(global, other));
        BizKbLib lib = new BizKbLib();
        lib.setId(5L);
        lib.setName("专项债券政策法规库");
        when(libMapper.selectById(5L)).thenReturn(lib);
        when(kbService.search("全局问题", 5L, 5)).thenReturn(List.of());

        RagEvalRunRequest request = new RagEvalRunRequest();
        request.setLibId(5L);
        BizRagEvalBatch batch = service.run(request, "张伟");

        assertThat(batch.getCaseTotal()).isEqualTo(1);
        verify(kbService).search("全局问题", 5L, 5);
        verify(kbService, never()).search("其他库问题", 5L, 5);
    }

    @Test
    @DisplayName("题库为空或超过单次上限时拒绝执行")
    void shouldRejectEmptyOrOversizedCaseSet() {
        when(caseMapper.selectList(any())).thenReturn(List.of());
        assertThatThrownBy(() -> service.run(new RagEvalRunRequest(), "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请先维护启用的评测问题集");

        List<BizRagEvalCase> oversized = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            oversized.add(evalCase((long) i, "问题" + i, "要点", null, 5));
        }
        when(caseMapper.selectList(any())).thenReturn(oversized);
        assertThatThrownBy(() -> service.run(new RagEvalRunRequest(), "张伟"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("最多");
        verify(batchMapper, never()).insert(any(BizRagEvalBatch.class));
    }

    @Test
    @DisplayName("保存问题集时规范要点分隔符、默认召回条数与启用状态")
    void shouldNormalizeCaseOnSave() {
        RagEvalCaseRequest request = new RagEvalCaseRequest();
        request.setQuestion("  专项债券资金如何管理  ");
        request.setExpectedKeywords(" 资金管理 | 专项债券 ｜资金管理 ");
        when(caseMapper.insert(any(BizRagEvalCase.class))).thenAnswer(invocation -> {
            BizRagEvalCase entity = invocation.getArgument(0);
            entity.setId(8L);
            return 1;
        });

        RagEvalCaseVO vo = service.saveCase(null, request);

        ArgumentCaptor<BizRagEvalCase> captor = ArgumentCaptor.forClass(BizRagEvalCase.class);
        verify(caseMapper).insert(captor.capture());
        BizRagEvalCase saved = captor.getValue();
        assertThat(saved.getQuestion()).isEqualTo("专项债券资金如何管理");
        assertThat(saved.getExpectedKeywords()).isEqualTo("资金管理|专项债券");
        assertThat(saved.getTopK()).isEqualTo(5);
        assertThat(saved.getStatus()).isEqualTo(BizRagEvalCase.STATUS_ENABLED);
        assertThat(vo.getId()).isEqualTo(8L);
        assertThat(vo.getLibName()).isEqualTo("全部知识库");
        verify(libMapper, never()).selectById(any());
        verify(docMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("要点为空或出处不属于所选知识库时拒绝保存")
    void shouldRejectInvalidCase() {
        RagEvalCaseRequest blank = new RagEvalCaseRequest();
        blank.setQuestion("问题");
        blank.setExpectedKeywords(" | ｜ ");
        assertThatThrownBy(() -> service.saveCase(null, blank))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("期望要点");

        RagEvalCaseRequest mismatch = new RagEvalCaseRequest();
        mismatch.setQuestion("问题");
        mismatch.setExpectedKeywords("要点");
        mismatch.setLibId(2L);
        mismatch.setExpectedDocId(9L);
        BizKbLib lib = new BizKbLib();
        lib.setId(2L);
        when(libMapper.selectById(2L)).thenReturn(lib);
        BizKbDoc doc = new BizKbDoc();
        doc.setId(9L);
        doc.setLibId(3L);
        when(docMapper.selectById(9L)).thenReturn(doc);
        assertThatThrownBy(() -> service.saveCase(null, mismatch))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不属于所选知识库");
    }

    @Test
    @DisplayName("导出明细 CSV 含批次汇总与逐题指标")
    void shouldExportCsv() {
        BizRagEvalBatch batch = new BizRagEvalBatch();
        batch.setId(3L);
        batch.setBatchNo("RAG-20261214120000123");
        batch.setLibId(null);
        batch.setTopK(5);
        batch.setCaseTotal(1);
        batch.setHitCount(1);
        batch.setMissCount(0);
        batch.setHitRate(new java.math.BigDecimal("1.0000"));
        batch.setRecallRate(new java.math.BigDecimal("0.5000"));
        batch.setCitationAccuracy(null);
        batch.setCitationCaseCount(0);
        batch.setRetrievalMethod("KEYWORD");
        batch.setAvgLatencyMs(12);
        batch.setOperator("张伟");
        batch.setCreateTime(LocalDateTime.of(2026, 12, 14, 12, 0));
        when(batchMapper.selectById(3L)).thenReturn(batch);
        BizRagEvalDetail detail = new BizRagEvalDetail();
        detail.setQuestion("资金如何管理");
        detail.setExpectedKeywords("资金管理|专项债券");
        detail.setHit(1);
        detail.setHitKeywords(1);
        detail.setKeywordTotal(2);
        detail.setRecallRate(new java.math.BigDecimal("0.5000"));
        detail.setCitationOk(null);
        detail.setCitedCount(3);
        detail.setExpectedCited(0);
        detail.setTopDocName("资金管理办法");
        detail.setTopSection("第一条");
        detail.setTopScore(new java.math.BigDecimal("0.9100"));
        detail.setLatencyMs(12);
        when(detailMapper.selectList(any())).thenReturn(List.of(detail));

        String csv = new String(service.exportCsv(3L), StandardCharsets.UTF_8);

        assertThat(csv).startsWith("\uFEFF");
        assertThat(csv).contains("RAG-20261214120000123");
        assertThat(csv).contains("检索方式,KEYWORD");
        assertThat(csv).contains("资金如何管理");
        assertThat(csv).contains("未配置");
        assertThat(csv).contains("资金管理办法");
    }

    @Test
    @DisplayName("看板按批次时间升序输出趋势，并按知识库/检索方式给出批次均值")
    void shouldBuildBoardTrendAndAggregates() {
        BizRagEvalBatch newest = batch(3L, "RAG-3", 5L, 5, 2, 2, "1.0000", "0.9000", "0.8000", 2,
                "HYBRID", 10, LocalDateTime.of(2026, 12, 14, 12, 10));
        BizRagEvalBatch older = batch(2L, "RAG-2", 5L, 5, 2, 0, "0.0000", "0.5000", null, 0,
                "KEYWORD", 20, LocalDateTime.of(2026, 12, 14, 12, 0));
        BizRagEvalBatch global = batch(1L, "RAG-1", null, 5, 1, 1, "1.0000", "1.0000", null, 0,
                "HYBRID", 30, LocalDateTime.of(2026, 12, 14, 11, 0));
        when(batchMapper.selectList(any())).thenReturn(List.of(newest, older, global));
        BizKbLib lib = new BizKbLib();
        lib.setId(5L);
        lib.setName("专项债券政策法规库");
        when(libMapper.selectBatchIds(any())).thenReturn(List.of(lib));

        RagEvalBoardVO board = service.board(null, null);

        assertThat(board.getLimit()).isEqualTo(20);
        assertThat(board.getLatest().getBatchNo()).isEqualTo("RAG-3");
        assertThat(board.getTrend()).extracting(RagEvalBoardVO.BatchMetric::getBatchNo)
                .containsExactly("RAG-1", "RAG-2", "RAG-3");
        assertThat(board.getTrend().get(0).getLibName()).isEqualTo("全部知识库");
        assertThat(board.getLatest().getLibName()).isEqualTo("专项债券政策法规库");

        RagEvalBoardVO.Aggregate libAgg = board.getByLib().stream()
                .filter(item -> "5".equals(item.getKey())).findFirst().orElseThrow();
        assertThat(libAgg.getBatchCount()).isEqualTo(2);
        assertThat(libAgg.getHitRate()).isEqualByComparingTo("0.5000");
        assertThat(libAgg.getRecallRate()).isEqualByComparingTo("0.7000");
        assertThat(libAgg.getCitationAccuracy()).isEqualByComparingTo("0.8000");
        assertThat(libAgg.getCitationBatchCount()).isEqualTo(1);
        assertThat(libAgg.getAvgLatencyMs()).isEqualTo(15);

        RagEvalBoardVO.Aggregate hybrid = board.getByMethod().stream()
                .filter(item -> "HYBRID".equals(item.getKey())).findFirst().orElseThrow();
        assertThat(hybrid.getName()).isEqualTo("混合检索");
        assertThat(hybrid.getBatchCount()).isEqualTo(2);
        assertThat(hybrid.getHitRate()).isEqualByComparingTo("1.0000");
        assertThat(hybrid.getCitationAccuracy()).isEqualByComparingTo("0.8000");
        RagEvalBoardVO.Aggregate keyword = board.getByMethod().stream()
                .filter(item -> "KEYWORD".equals(item.getKey())).findFirst().orElseThrow();
        assertThat(keyword.getName()).isEqualTo("关键词检索");
        assertThat(keyword.getCitationAccuracy()).isNull();
        assertThat(board.getGeneratedAt()).isNotBlank();
    }

    @Test
    @DisplayName("无评测批次时看板返回空趋势，不伪造指标")
    void shouldReturnEmptyBoard() {
        when(batchMapper.selectList(any())).thenReturn(List.of());

        RagEvalBoardVO board = service.board(10, null);

        assertThat(board.getLimit()).isEqualTo(10);
        assertThat(board.getLatest()).isNull();
        assertThat(board.getTrend()).isEmpty();
        assertThat(board.getByLib()).isEmpty();
        assertThat(board.getByMethod()).isEmpty();
        verify(libMapper, never()).selectBatchIds(any());
    }

    @Test
    @DisplayName("看板按检索范围筛选批次，范围不存在时拒绝")
    void shouldFilterBoardByLib() {
        BizKbLib lib = new BizKbLib();
        lib.setId(5L);
        lib.setName("专项债券政策法规库");
        when(libMapper.selectById(5L)).thenReturn(lib);
        when(batchMapper.selectList(any())).thenReturn(List.of(
                batch(2L, "RAG-2", 5L, 5, 1, 1, "1.0000", "1.0000", null, 0,
                        "HYBRID", 8, LocalDateTime.of(2026, 12, 14, 12, 0))));
        when(libMapper.selectBatchIds(any())).thenReturn(List.of(lib));

        RagEvalBoardVO board = service.board(10, 5L);

        assertThat(board.getTrend()).hasSize(1);
        assertThat(board.getByLib()).hasSize(1);
        assertThat(board.getByLib().get(0).getName()).isEqualTo("专项债券政策法规库");
        assertThatThrownBy(() -> service.board(20, 9L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("知识库不存在");
    }

    @Test
    @DisplayName("批次对比输出指标差与逐题变化分类")
    void shouldCompareBatches() {
        BizRagEvalBatch base = batch(1L, "RAG-BASE", null, 5, 5, 3, "0.6000", "0.6000", "0.5000", 2,
                "HYBRID", 12, LocalDateTime.of(2026, 12, 14, 10, 0));
        BizRagEvalBatch target = batch(2L, "RAG-TARGET", null, 3, 4, 2, "0.5000", "0.7000", null, 0,
                "HYBRID", 20, LocalDateTime.of(2026, 12, 14, 11, 0));
        when(batchMapper.selectById(1L)).thenReturn(base);
        when(batchMapper.selectById(2L)).thenReturn(target);
        when(detailMapper.selectList(any())).thenReturn(
                List.of(detail(11L, "同一题", 1, "1.0000", 1),
                        detail(12L, "新增命中题", 0, "0.0000", null),
                        detail(13L, "新增未命中题", 1, "1.0000", null),
                        detail(14L, "两批都未命中", 0, "0.5000", null),
                        detail(15L, "仅基准题", 1, "1.0000", null)),
                List.of(detail(11L, "同一题", 1, "1.0000", 1),
                        detail(12L, "新增命中题", 1, "1.0000", null),
                        detail(13L, "新增未命中题", 0, "1.0000", null),
                        detail(14L, "两批都未命中", 0, "0.5000", null),
                        detail(16L, "仅对比题", 1, "1.0000", null)));

        RagEvalCompareVO compare = service.compare(1L, 2L);

        assertThat(compare.getDelta().getHitRate()).isEqualByComparingTo("-0.1000");
        assertThat(compare.getDelta().getRecallRate()).isEqualByComparingTo("0.1000");
        assertThat(compare.getDelta().getCitationAccuracy()).isNull();
        assertThat(compare.getDelta().getAvgLatencyMs()).isEqualTo(8);
        assertThat(compare.getDelta().getCaseTotal()).isEqualTo(-1);
        assertThat(compare.getCounts().getCommon()).isEqualTo(4);
        assertThat(compare.getCounts().getSame()).isEqualTo(1);
        assertThat(compare.getCounts().getNewlyHit()).isEqualTo(1);
        assertThat(compare.getCounts().getNewlyMiss()).isEqualTo(1);
        assertThat(compare.getCounts().getStillMiss()).isEqualTo(1);
        assertThat(compare.getCounts().getOnlyInBase()).isEqualTo(1);
        assertThat(compare.getCounts().getOnlyInTarget()).isEqualTo(1);
        assertThat(compare.getItems().get(0).getChange()).isEqualTo("NEWLY_MISS");
        assertThat(compare.getItems().get(0).getQuestion()).isEqualTo("新增未命中题");
        assertThat(compare.getWarnings()).hasSize(1);
        assertThat(compare.getWarnings().get(0)).contains("召回条数");
        assertThat(compare.getBase().getBatchNo()).isEqualTo("RAG-BASE");
        assertThat(compare.getTarget().getBatchNo()).isEqualTo("RAG-TARGET");
    }

    @Test
    @DisplayName("对比参数缺失、同批次或批次不存在时拒绝")
    void shouldRejectInvalidCompare() {
        assertThatThrownBy(() -> service.compare(null, 2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请选择两个评测批次");
        assertThatThrownBy(() -> service.compare(2L, 2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请选择不同的批次");
        assertThatThrownBy(() -> service.compare(9L, 2L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("评测批次不存在");
    }

    private BizRagEvalBatch batch(Long id, String batchNo, Long libId, Integer topK, int caseTotal, int hitCount,
                                  String hitRate, String recallRate, String citation, int citationCases,
                                  String method, int latency, LocalDateTime createTime) {
        BizRagEvalBatch batch = new BizRagEvalBatch();
        batch.setId(id);
        batch.setBatchNo(batchNo);
        batch.setLibId(libId);
        batch.setTopK(topK);
        batch.setCaseTotal(caseTotal);
        batch.setHitCount(hitCount);
        batch.setMissCount(caseTotal - hitCount);
        batch.setHitRate(new java.math.BigDecimal(hitRate));
        batch.setRecallRate(new java.math.BigDecimal(recallRate));
        batch.setCitationAccuracy(citation == null ? null : new java.math.BigDecimal(citation));
        batch.setCitationCaseCount(citationCases);
        batch.setRetrievalMethod(method);
        batch.setAvgLatencyMs(latency);
        batch.setCreateTime(createTime);
        return batch;
    }

    private BizRagEvalDetail detail(Long caseId, String question, int hit, String recall, Integer citationOk) {
        BizRagEvalDetail detail = new BizRagEvalDetail();
        detail.setCaseId(caseId);
        detail.setQuestion(question);
        detail.setHit(hit);
        detail.setRecallRate(new java.math.BigDecimal(recall));
        detail.setCitationOk(citationOk);
        return detail;
    }

    private BizRagEvalCase evalCase(Long id, String question, String keywords, Long docId, Integer topK) {
        BizRagEvalCase item = new BizRagEvalCase();
        item.setId(id);
        item.setQuestion(question);
        item.setExpectedKeywords(keywords);
        item.setExpectedDocId(docId);
        item.setTopK(topK);
        item.setStatus(BizRagEvalCase.STATUS_ENABLED);
        item.setCreateTime(LocalDateTime.now());
        return item;
    }

    private KbSearchResultVO result(Long docId, String docName, String section, String content, Double score) {
        KbSearchResultVO vo = new KbSearchResultVO();
        vo.setDocId(docId);
        vo.setDocName(docName);
        vo.setSection(section);
        vo.setContent(content);
        vo.setScore(score);
        vo.setMethod("HYBRID");
        return vo;
    }
}
