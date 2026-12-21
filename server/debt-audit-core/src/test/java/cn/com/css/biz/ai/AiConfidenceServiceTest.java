package cn.com.css.biz.ai;

import cn.com.css.biz.ai.impl.AiConfidenceServiceImpl;
import cn.com.css.biz.config.AiSimilarityProperties;
import cn.com.css.biz.config.SmallModelProperties;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import org.junit.jupiter.api.BeforeEach;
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
class AiConfidenceServiceTest {

    @Mock
    private SysParamMapper paramMapper;

    private AiConfidenceService service;

    @BeforeEach
    void setUp() {
        SmallModelProperties small = new SmallModelProperties(); // 默认 0.75
        AiSimilarityProperties similarity = new AiSimilarityProperties(); // 默认 0.82
        service = new AiConfidenceServiceImpl(small, similarity, paramMapper);
    }

    private SysParam param(String key, String value) {
        SysParam p = new SysParam();
        p.setParamKey(key);
        p.setParamValue(value);
        return p;
    }

    @Test
    @DisplayName("参数缺失时回落 yml 默认值")
    void fallsBackToYmlDefault() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of());

        assertThat(service.threshold(AiConfidenceService.SCENE_DOC_CLASSIFY)).isEqualTo(0.75);
        assertThat(service.threshold(AiConfidenceService.SCENE_SENSITIVE)).isEqualTo(0.75);
        assertThat(service.threshold(AiConfidenceService.SCENE_MULTIMODAL)).isEqualTo(0.75);
        assertThat(service.threshold(AiConfidenceService.SCENE_SIMILARITY)).isEqualTo(0.82);
    }

    @Test
    @DisplayName("sys_param 配置覆盖默认值，未配置场景仍回落")
    void overridesBySysParam() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of(
                param("ai.confidence.doc_classify", "0.90"),
                param("ai.confidence.similarity", "0.60")));

        assertThat(service.threshold(AiConfidenceService.SCENE_DOC_CLASSIFY)).isEqualTo(0.90);
        assertThat(service.threshold(AiConfidenceService.SCENE_SIMILARITY)).isEqualTo(0.60);
        assertThat(service.threshold(AiConfidenceService.SCENE_MULTIMODAL)).isEqualTo(0.75);
    }

    @Test
    @DisplayName("参数值非法时回落默认值")
    void fallsBackOnInvalidValue() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of(
                param("ai.confidence.sensitive", "abc")));

        assertThat(service.threshold(AiConfidenceService.SCENE_SENSITIVE)).isEqualTo(0.75);
    }

    @Test
    @DisplayName("越界值夹取到 [0,1]")
    void clampsOutOfRange() {
        when(paramMapper.selectParams(anyList())).thenReturn(List.of(
                param("ai.confidence.doc_classify", "1.5"),
                param("ai.confidence.multimodal", "-0.3")));

        assertThat(service.threshold(AiConfidenceService.SCENE_DOC_CLASSIFY)).isEqualTo(1.0);
        assertThat(service.threshold(AiConfidenceService.SCENE_MULTIMODAL)).isEqualTo(0.0);
    }

    @Test
    @DisplayName("未知或空场景回落默认值并夹取")
    void unknownSceneFallsBack() {
        // 未知场景 keyOf 返回 null，不查询 sys_param，直接回落 yml 默认值
        assertThat(service.threshold("unknown")).isEqualTo(0.75);
        assertThat(service.threshold(null)).isEqualTo(0.75);
    }
}
