package cn.com.css.biz.service;

import cn.com.css.biz.dto.SliceStrategy;
import cn.com.css.biz.dto.SliceStrategyVO;
import cn.com.css.biz.service.impl.SliceStrategyServiceImpl;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class SliceStrategyServiceTest {

    @Mock
    private SysParamMapper paramMapper;

    private SliceStrategyService service() {
        return new SliceStrategyServiceImpl(paramMapper);
    }

    private SysParam param(String key, String value) {
        SysParam param = new SysParam();
        param.setParamKey(key);
        param.setParamValue(value);
        return param;
    }

    @Test
    @DisplayName("参数缺失时回落内置默认策略")
    void shouldFallbackToDefaults() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of());

        SliceStrategy strategy = service().current();

        assertThat(strategy.chunkSize()).isEqualTo(SliceStrategyService.DEFAULT_CHUNK_SIZE);
        assertThat(strategy.overlap()).isEqualTo(SliceStrategyService.DEFAULT_OVERLAP);
        assertThat(strategy.sectionMax()).isEqualTo(SliceStrategyService.DEFAULT_SECTION_MAX);
        assertThat(strategy.tableMax()).isEqualTo(SliceStrategyService.DEFAULT_TABLE_MAX);
        assertThat(strategy.headingDetect()).isTrue();
    }

    @Test
    @DisplayName("按 sys_param 读取覆盖默认值，重叠不超过片段长度一半")
    void shouldReadParams() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of(
                param(SliceStrategyService.KEY_CHUNK_SIZE, "800"),
                param(SliceStrategyService.KEY_OVERLAP, "500"),
                param(SliceStrategyService.KEY_SECTION_MAX, "60"),
                param(SliceStrategyService.KEY_TABLE_MAX, "2000"),
                param(SliceStrategyService.KEY_HEADING_DETECT, "false")));

        SliceStrategy strategy = service().current();

        assertThat(strategy.chunkSize()).isEqualTo(800);
        assertThat(strategy.overlap()).isEqualTo(400);
        assertThat(strategy.sectionMax()).isEqualTo(60);
        assertThat(strategy.tableMax()).isEqualTo(2000);
        assertThat(strategy.headingDetect()).isFalse();
    }

    @Test
    @DisplayName("非法值回落默认，越界值按边界夹取")
    void shouldClampAndFallback() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of(
                param(SliceStrategyService.KEY_CHUNK_SIZE, "abc"),
                param(SliceStrategyService.KEY_OVERLAP, "-10"),
                param(SliceStrategyService.KEY_SECTION_MAX, "2"),
                param(SliceStrategyService.KEY_TABLE_MAX, "9999"),
                param(SliceStrategyService.KEY_HEADING_DETECT, "maybe")));

        SliceStrategy strategy = service().current();

        assertThat(strategy.chunkSize()).isEqualTo(SliceStrategyService.DEFAULT_CHUNK_SIZE);
        assertThat(strategy.overlap()).isZero();
        assertThat(strategy.sectionMax()).isEqualTo(SliceStrategyService.SECTION_MAX_MIN);
        assertThat(strategy.tableMax()).isEqualTo(SliceStrategyService.TABLE_MAX_MAX);
        assertThat(strategy.headingDetect()).isTrue();

        when(paramMapper.selectParams(anyList())).thenReturn(List.of(
                param(SliceStrategyService.KEY_CHUNK_SIZE, "50")));
        assertThat(service().current().chunkSize()).isEqualTo(SliceStrategyService.CHUNK_SIZE_MIN);
    }

    @Test
    @DisplayName("试算覆盖参数按当前生效值归一化并夹取")
    void shouldNormalizeOverrides() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of());

        SliceStrategy strategy = service().normalize(300, 200, null, 5000, false);

        assertThat(strategy.chunkSize()).isEqualTo(300);
        assertThat(strategy.overlap()).isEqualTo(150);
        assertThat(strategy.sectionMax()).isEqualTo(SliceStrategyService.DEFAULT_SECTION_MAX);
        assertThat(strategy.tableMax()).isEqualTo(SliceStrategyService.TABLE_MAX_MAX);
        assertThat(strategy.headingDetect()).isFalse();
    }

    @Test
    @DisplayName("展示当前策略、默认值、取值范围与参数键")
    void shouldDescribeStrategy() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of(
                param(SliceStrategyService.KEY_CHUNK_SIZE, "600")));

        SliceStrategyVO vo = service().describe();

        assertThat(vo.getChunkSize()).isEqualTo(600);
        assertThat(vo.getDefaultChunkSize()).isEqualTo(SliceStrategyService.DEFAULT_CHUNK_SIZE);
        assertThat(vo.getOverlapMax()).isEqualTo(300);
        assertThat(vo.getParamKeys()).containsExactly(
                "ai.slice.chunk_size", "ai.slice.overlap", "ai.slice.section_max",
                "ai.slice.table_max", "ai.slice.heading_detect");
        assertThat(vo.getNotice()).contains("参数配置").contains("试算");
    }
}
