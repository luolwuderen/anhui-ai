package cn.com.css.biz.service;

import cn.com.css.biz.dto.EvaluationReportVO;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorEval;
import cn.com.css.biz.mapper.BizIndicatorEvalMapper;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.service.impl.EvaluationServiceImpl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class EvaluationServiceTest {

    @Mock
    private BizIndicatorEvalMapper evalMapper;
    @Mock
    private BizIndicatorMapper indicatorMapper;

    private EvaluationService service;

    @BeforeEach
    void setUp() {
        service = new EvaluationServiceImpl(evalMapper, indicatorMapper);
    }

    @Test
    @DisplayName("执行评测按指标生成准确率与漏取率报告")
    void shouldRunEvaluationAndSummarize() {
        when(indicatorMapper.selectList(any())).thenReturn(List.of(
                indicator(11L, "IMPL-A01", "项目名称"),
                indicator(12L, "IMPL-A04", "项目总投资")
        ));
        List<BizIndicatorEval> saved = new ArrayList<>();
        doAnswer(invocation -> {
            saved.add(invocation.getArgument(0));
            return 1;
        }).when(evalMapper).insert(any(BizIndicatorEval.class));
        when(evalMapper.selectList(any())).thenAnswer(invocation -> saved);

        EvaluationReportVO report = service.run();

        assertThat(report.getBatchNo()).startsWith("EVAL-");
        assertThat(report.getIndicatorCount()).isEqualTo(2);
        assertThat(report.getAccuracy()).isNotNull();
        assertThat(report.getMissRate()).isNotNull();
        assertThat(report.getRecords()).hasSize(2);
        assertThat(report.getRecords().get(0).getHitCount()
                + report.getRecords().get(0).getMissCount()).isEqualTo(20);
    }

    @Test
    @DisplayName("指定批次返回该批次评测明细")
    void shouldReportByBatchNo() {
        BizIndicatorEval eval = new BizIndicatorEval();
        eval.setBatchNo("EVAL-20261201");
        eval.setAccuracy(new java.math.BigDecimal("0.9500"));
        eval.setMissRate(new java.math.BigDecimal("0.0500"));
        when(evalMapper.selectList(any())).thenReturn(List.of(eval));

        EvaluationReportVO report = service.report("EVAL-20261201");

        assertThat(report.getBatchNo()).isEqualTo("EVAL-20261201");
        assertThat(report.getAccuracy()).isEqualByComparingTo("0.95");
        assertThat(report.getRecords()).hasSize(1);
    }

    @Test
    @DisplayName("无评测数据时返回空报告")
    void shouldReturnEmptyReport() {
        when(evalMapper.selectList(any())).thenReturn(List.of());

        EvaluationReportVO report = service.report(null);

        assertThat(report.getBatchNo()).isNull();
        assertThat(report.getRecords()).isEmpty();
    }

    private BizIndicator indicator(Long id, String code, String name) {
        BizIndicator indicator = new BizIndicator();
        indicator.setId(id);
        indicator.setLevel(2);
        indicator.setCode(code);
        indicator.setName(name);
        indicator.setStatus(BizIndicator.STATUS_ENABLED);
        return indicator;
    }
}
