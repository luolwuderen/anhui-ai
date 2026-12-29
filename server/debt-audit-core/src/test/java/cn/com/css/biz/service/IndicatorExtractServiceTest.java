package cn.com.css.biz.service;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.exception.AiModelException;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.mapper.BizAiPromptMapper;
import cn.com.css.biz.service.impl.AiPromptServiceImpl;
import cn.com.css.biz.service.impl.IndicatorExtractServiceImpl;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.mapper.SysDictItemMapper;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

@ExtendWith(MockitoExtension.class)
class IndicatorExtractServiceTest {

    @Mock
    private AiModelGateway gateway;
    @Mock
    private KbService kbService;
    @Mock
    private BizAiPromptMapper promptMapper;
    @Mock
    private SysDictItemMapper dictItemMapper;

    private IndicatorExtractService service;

    @BeforeEach
    void setUp() {
        service = new IndicatorExtractServiceImpl(gateway, kbService, new ObjectMapper(),
                new AiPromptServiceImpl(promptMapper, dictItemMapper));
    }

    @Test
    @DisplayName("模型已接入时单指标走真实提取，解析 JSON 并计算置信度")
    void shouldExtractOneViaModel() {
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(any(AiChatScene.class), anyString(), anyString(), anyBoolean(), any()))
                .thenReturn(chat("{\"value\":\"45,300\",\"basis\":\"本项目总投资 45,300 万元\","
                        + "\"page\":3,\"confidence\":0.92,\"found\":true}"));

        IndicatorExtractService.Result result = service.extractOne(indicator(11L, "IMPL-A01", "项目总投资"),
                "本项目总投资 45,300 万元", 99L);

        assertThat(result.getMethod()).isEqualTo(IndicatorExtractService.METHOD_LLM);
        assertThat(result.getModel()).isEqualTo("Qwen3.5");
        assertThat(result.isFound()).isTrue();
        assertThat(result.getValue()).isEqualTo("45,300");
        assertThat(result.getSourcePage()).isEqualTo(3);
        assertThat(result.getSourceFragment()).contains("总投资");
        assertThat(result.getConfidence()).isEqualByComparingTo("0.9200");
        assertThat(result.getMessage()).contains("真实提取完成");
    }

    @Test
    @DisplayName("试提取时使用传入的 AI 指标提取提示词作为提取词")
    void shouldUsePromptOverrideForTrialExtraction() {
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(any(AiChatScene.class), anyString(), anyString(), anyBoolean(), any()))
                .thenReturn(chat("{\"value\":\"45,300\",\"basis\":\"本项目总投资 45,300 万元\","
                        + "\"page\":3,\"confidence\":0.92,\"found\":true}"));
        BizIndicator indicator = indicator(11L, "IMPL-A01", "项目总投资");
        indicator.setPromptExtract("旧的提取提示词");

        service.extractTrialOne(indicator, "本项目总投资 45,300 万元", null, "请提取总投资金额作为提取词");

        ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
        verify(gateway).chat(any(AiChatScene.class), anyString(), userPrompt.capture(), anyBoolean(), any());
        assertThat(userPrompt.getValue())
                .contains("请提取总投资金额作为提取词")
                .doesNotContain("旧的提取提示词");
    }

    @Test
    @DisplayName("试提取未接入模型时直接失败，不使用本地规则兜底")
    void shouldFailTrialExtractionWhenModelNotConfigured() {
        when(gateway.isConfigured()).thenReturn(false);

        assertThatThrownBy(() -> service.extractTrialOne(
                indicator(11L, "IMPL-A01", "项目总投资"), "材料片段", null, "提取项目总投资"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("试提取失败")
                .hasMessageContaining("未接入模型");
        verify(gateway, never()).chat(any(AiChatScene.class), anyString(), anyString(), anyBoolean(), any());
    }

    @Test
    @DisplayName("试提取模型调用失败时直接失败，不降级本地兜底")
    void shouldFailTrialExtractionWhenModelThrows() {
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(any(AiChatScene.class), anyString(), anyString(), anyBoolean(), any()))
                .thenThrow(new AiModelException(AiModelException.UNAVAILABLE, "服务不可用", true, null));

        assertThatThrownBy(() -> service.extractTrialOne(
                indicator(11L, "IMPL-A01", "项目总投资"), "材料片段", null, "提取项目总投资"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("试提取失败")
                .hasMessageContaining("服务不可用");
    }

    @Test
    @DisplayName("未取到时置信度压低并标注缺失原因，模型置信度越界被夹取")
    void shouldClampConfidenceAndMarkMissing() {
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(any(AiChatScene.class), anyString(), anyString(), anyBoolean(), any()))
                .thenReturn(chat("{\"value\":\"\",\"basis\":\"\",\"page\":0,\"confidence\":1.5,\"found\":false}"));

        IndicatorExtractService.Result result = service.extractOne(
                indicator(12L, "IMPL-A02", "资本金到位金额"), "材料片段", null);

        assertThat(result.isFound()).isFalse();
        assertThat(result.getMissingReason()).contains("未检索到");
        assertThat(result.getConfidence()).isEqualByComparingTo("0.1500");
    }

    @Test
    @DisplayName("未接入模型通道时降级本地兜底，明确标注且不冒充模型输出")
    void shouldFallbackWhenModelNotConfigured() {
        when(gateway.isConfigured()).thenReturn(false);

        IndicatorExtractService.Result result = service.extractOne(
                indicator(11L, "IMPL-A01", "项目总投资"), "材料片段", null);

        assertThat(result.getMethod()).isEqualTo(IndicatorExtractService.METHOD_LOCAL);
        assertThat(result.getModel()).isNull();
        assertThat(result.getConfidence()).isEqualByComparingTo("0.5000");
        assertThat(result.getMessage()).contains("本地规则兜底").contains("非真实提取");
        assertThat(result.getValue()).isNotBlank();
    }

    @Test
    @DisplayName("模型调用异常时降级本地兜底，不向上抛出")
    void shouldFallbackWhenModelThrows() {
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(any(AiChatScene.class), anyString(), anyString(), anyBoolean(), any()))
                .thenThrow(new AiModelException(AiModelException.UNAVAILABLE, "服务不可用", true, null));

        IndicatorExtractService.Result result = service.extractOne(
                indicator(11L, "IMPL-A01", "项目总投资"), "材料片段", null);

        assertThat(result.getMethod()).isEqualTo(IndicatorExtractService.METHOD_LOCAL);
        assertThat(result.getMessage()).contains("模型通道不可用");
    }

    @Test
    @DisplayName("多指标合并提取一次调用返回全部结果，缺失项标注未取到")
    void shouldExtractManyInOneCall() {
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(any(AiChatScene.class), anyString(), anyString(), anyBoolean(), any()))
                .thenReturn(chat("{\"IMPL-A01\":{\"value\":\"45,300\",\"basis\":\"总投资 45,300 万元\","
                        + "\"page\":1,\"confidence\":0.9,\"found\":true},"
                        + "\"IMPL-A02\":{\"value\":\"\",\"basis\":\"\",\"page\":0,\"confidence\":0.1,\"found\":false}}"));

        List<BizIndicator> indicators = List.of(
                indicator(11L, "IMPL-A01", "项目总投资"),
                indicator(12L, "IMPL-A02", "资本金到位金额"),
                indicator(13L, "IMPL-A03", "建设工期"));

        Map<Long, IndicatorExtractService.Result> results =
                service.extractMany(indicators, "材料片段", 99L);

        assertThat(results).hasSize(3);
        assertThat(results.get(11L).isFound()).isTrue();
        assertThat(results.get(11L).getValue()).isEqualTo("45,300");
        assertThat(results.get(12L).isFound()).isFalse();
        assertThat(results.get(12L).getConfidence()).isEqualByComparingTo("0.1000");
        assertThat(results.get(13L).isFound()).isFalse();
        assertThat(results.get(13L).getMissingReason()).contains("模型未返回");
    }

    @Test
    @DisplayName("上下文为空时从知识库检索片段拼接")
    void shouldRetrieveContextFromKb() {
        KbSearchResultVO vo = new KbSearchResultVO();
        vo.setDocName("《实施方案》");
        vo.setPageNo(2);
        vo.setContent("项目总投资 45,300 万元");
        when(kbService.search(anyString(), any(), anyInt())).thenReturn(List.of(vo));

        String context = service.retrieveContext("城东产业园", "《实施方案》");

        assertThat(context).contains("《实施方案》").contains("第2页").contains("45,300");
        verify(kbService).search(anyString(), any(), anyInt());
    }

    @Test
    @DisplayName("项目上下文只检索绑定的项目库，并返回库标识与范围")
    void shouldRetrieveProjectScopedContext() {
        BizKbLib lib = new BizKbLib();
        lib.setId(14L);
        lib.setName("合肥新桥S1线项目资料库");
        KbSearchResultVO vo = new KbSearchResultVO();
        vo.setDocName("实施方案.txt");
        vo.setContent("合肥新桥S1线项目总投资。");
        when(kbService.searchProject(anyString(), eq(15L), anyInt()))
                .thenReturn(new KbService.ProjectSearchResult(lib, List.of(vo)));

        IndicatorExtractService.Context context =
                service.retrieveContext("合肥新桥S1线", "实施方案", 15L);

        assertThat(context.scope()).isEqualTo("PROJECT");
        assertThat(context.libId()).isEqualTo(14L);
        assertThat(context.libName()).isEqualTo("合肥新桥S1线项目资料库");
        assertThat(context.hitCount()).isEqualTo(1);
        assertThat(context.text()).contains("合肥新桥S1线项目总投资");
        verify(kbService, never()).search(anyString(), any(), anyInt());
    }

    @Test
    @DisplayName("项目未绑定知识库时不回退全局检索，避免跨项目材料串用")
    void shouldNotFallbackToGlobalWhenProjectLibMissing() {
        when(kbService.searchProject(anyString(), eq(15L), anyInt()))
                .thenReturn(new KbService.ProjectSearchResult(null, List.of()));

        IndicatorExtractService.Context context =
                service.retrieveContext("合肥新桥S1线", "实施方案", 15L);

        assertThat(context.scope()).isEqualTo("PROJECT");
        assertThat(context.text()).isEmpty();
        assertThat(context.message()).contains("未绑定").contains("未回退全局库");
        verify(kbService, never()).search(anyString(), any(), anyInt());
    }

    private AiChatResult chat(String content) {
        return new AiChatResult(AiChatScene.INDICATOR.name(), "Qwen3.5", content, "",
                100, 50, 0, 150, 0, 200L);
    }

    private BizIndicator indicator(Long id, String code, String name) {
        BizIndicator indicator = new BizIndicator();
        indicator.setId(id);
        indicator.setCode(code);
        indicator.setShortCode(code.substring(code.indexOf('-') + 1));
        indicator.setName(name);
        indicator.setDocName("《实施方案》");
        indicator.setExtractMode(BizIndicator.MODE_LLM);
        indicator.setPromptExtract("提取" + name);
        return indicator;
    }
}
