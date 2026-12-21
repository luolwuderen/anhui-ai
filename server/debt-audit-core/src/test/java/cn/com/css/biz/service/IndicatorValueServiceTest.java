package cn.com.css.biz.service;

import cn.com.css.biz.dto.IndicatorCorrectionRequest;
import cn.com.css.biz.entity.BizIndicatorValue;
import cn.com.css.biz.entity.BizIndicatorValueLog;
import cn.com.css.biz.mapper.BizIndicatorValueLogMapper;
import cn.com.css.biz.mapper.BizIndicatorValueMapper;
import cn.com.css.biz.service.impl.IndicatorValueServiceImpl;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IndicatorValueServiceTest {

    @Mock
    private BizIndicatorValueMapper valueMapper;
    @Mock
    private BizIndicatorValueLogMapper valueLogMapper;

    private IndicatorValueService service;

    @BeforeEach
    void setUp() {
        service = new IndicatorValueServiceImpl(valueMapper, valueLogMapper);
    }

    @Test
    @DisplayName("人工修正记录前后值并标记已修正")
    void shouldCorrectValueWithLog() {
        BizIndicatorValue value = new BizIndicatorValue();
        value.setId(1L);
        value.setRoundNo(1);
        value.setValueText("45,300");
        value.setMissingReason("未取到");
        when(valueMapper.selectById(1L)).thenReturn(value);
        IndicatorCorrectionRequest request = new IndicatorCorrectionRequest();
        request.setValue("45,800");
        request.setReason("核对实施方案原文");

        BizIndicatorValue corrected = service.correct(1L, request, "李晨霞");

        assertThat(corrected.getValueText()).isEqualTo("45,800");
        assertThat(corrected.getCorrected()).isEqualTo(1);
        assertThat(corrected.getMissingReason()).isNull();
        ArgumentCaptor<BizIndicatorValueLog> captor = ArgumentCaptor.forClass(BizIndicatorValueLog.class);
        verify(valueLogMapper).insert(captor.capture());
        assertThat(captor.getValue().getBeforeValue()).isEqualTo("45,300");
        assertThat(captor.getValue().getAfterValue()).isEqualTo("45,800");
        assertThat(captor.getValue().getOperator()).isEqualTo("李晨霞");
        verify(valueMapper).updateById(value);
    }

    @Test
    @DisplayName("覆盖工作流运行指标时先清理旧值并写入轮次")
    void shouldReplaceRunValues() {
        BizIndicatorValue value = new BizIndicatorValue();
        value.setIndicatorCode("FIN-B10");
        value.setValueText("1.61");

        service.replaceRunValues(20L, 15L, java.util.List.of(value));

        verify(valueMapper).delete(any());
        ArgumentCaptor<BizIndicatorValue> captor = ArgumentCaptor.forClass(BizIndicatorValue.class);
        verify(valueMapper).insert(captor.capture());
        BizIndicatorValue saved = captor.getValue();
        assertThat(saved.getRunId()).isEqualTo(20L);
        assertThat(saved.getProjectId()).isEqualTo(15L);
        assertThat(saved.getRoundNo()).isEqualTo(1);
        assertThat(saved.getCorrected()).isZero();
        assertThat(saved.getCreateTime()).isNotNull();
    }

    @Test
    @DisplayName("指标值不存在时拒绝修正")
    void shouldRejectMissingValue() {
        IndicatorCorrectionRequest request = new IndicatorCorrectionRequest();
        request.setValue("45,800");

        assertThatThrownBy(() -> service.correct(99L, request, "李晨霞"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("指标值不存在");
    }
}
