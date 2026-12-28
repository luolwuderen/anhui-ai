package cn.com.css.biz.service;

import cn.com.css.biz.dto.RevenueBenchmarkSaveRequest;
import cn.com.css.biz.entity.BizRevenueBenchmark;
import cn.com.css.biz.mapper.BizRevenueBenchmarkMapper;
import cn.com.css.biz.service.impl.RevenueBenchmarkServiceImpl;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RevenueBenchmarkServiceTest {

    @Mock private BizRevenueBenchmarkMapper benchmarkMapper;
    @Mock private SysDictItemMapper dictItemMapper;

    private RevenueBenchmarkService service;

    @BeforeEach
    void setUp() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, BizRevenueBenchmark.class);
        service = new RevenueBenchmarkServiceImpl(benchmarkMapper, dictItemMapper);

        SysDictItem item = new SysDictItem();
        item.setTypeCode("revenue_income_type");
        item.setCode("TUITION");
        lenient().when(dictItemMapper.selectListWithTenantFallback(any())).thenReturn(List.of(item));
    }

    @Test
    @DisplayName("待采集基准可先保存，地区编码默认 ALL")
    void shouldSavePendingBenchmark() {
        when(benchmarkMapper.selectList(any())).thenReturn(List.of());
        BizRevenueBenchmark saved = new BizRevenueBenchmark();
        saved.setId(31L);
        when(benchmarkMapper.insert(any(BizRevenueBenchmark.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, BizRevenueBenchmark.class).setId(31L);
            return 1;
        });
        when(benchmarkMapper.selectById(31L)).thenReturn(saved);

        RevenueBenchmarkSaveRequest request = request("PENDING_DATA");
        request.setRegionCode(" ");
        request.setRegionName(" ");

        BizRevenueBenchmark result = service.save(request);

        assertThat(result.getId()).isEqualTo(31L);
        ArgumentCaptor<BizRevenueBenchmark> captor = ArgumentCaptor.forClass(BizRevenueBenchmark.class);
        verify(benchmarkMapper).insert(captor.capture());
        assertThat(captor.getValue().getRegionCode()).isEqualTo("ALL");
        assertThat(captor.getValue().getRegionName()).isEqualTo("通用基准");
    }

    @Test
    @DisplayName("启用基准缺少来源、生效日期或阈值时拒绝")
    void shouldRejectIncompleteEnabledBenchmark() {
        RevenueBenchmarkSaveRequest missingSource = request("ENABLED");
        missingSource.setEffectiveDate(LocalDate.now());
        missingSource.setPriceUpperLimit(new BigDecimal("600"));

        assertThatThrownBy(() -> service.save(missingSource))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("来源名称");

        RevenueBenchmarkSaveRequest missingThreshold = request("ENABLED");
        missingThreshold.setSourceName("省收费目录");
        missingThreshold.setEffectiveDate(LocalDate.now());

        assertThatThrownBy(() -> service.save(missingThreshold))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("至少维护一项");
        verify(benchmarkMapper, never()).insert(any(BizRevenueBenchmark.class));
    }

    @Test
    @DisplayName("同类型/地区/维度基准已存在时更新而不是重复新增")
    void shouldUpsertByNaturalKey() {
        BizRevenueBenchmark existing = new BizRevenueBenchmark();
        existing.setId(41L);
        existing.setIncomeType("TUITION");
        existing.setRegionCode("ALL");
        when(benchmarkMapper.selectList(any())).thenReturn(List.of(existing));
        when(benchmarkMapper.selectById(41L)).thenReturn(existing);

        RevenueBenchmarkSaveRequest request = request("PENDING_DATA");
        service.save(request);

        verify(benchmarkMapper, never()).insert(any(BizRevenueBenchmark.class));
        verify(benchmarkMapper).update(any(), any());
    }

    @Test
    @DisplayName("非 23 类收入编码不能保存")
    void shouldRejectUnknownIncomeType() {
        RevenueBenchmarkSaveRequest request = request("PENDING_DATA");
        request.setIncomeType("UNKNOWN");

        assertThatThrownBy(() -> service.save(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("23 类");
        verify(benchmarkMapper, never()).insert(any(BizRevenueBenchmark.class));
    }

    private RevenueBenchmarkSaveRequest request(String status) {
        RevenueBenchmarkSaveRequest request = new RevenueBenchmarkSaveRequest();
        request.setIncomeType("TUITION");
        request.setStatus(status);
        return request;
    }
}
