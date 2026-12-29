package cn.com.css.biz.service;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.exception.AiModelException;
import cn.com.css.biz.dto.IndicatorPromptPolishRequest;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.service.impl.IndicatorPromptServiceImpl;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IndicatorPromptServiceTest {

    @Mock
    private BizIndicatorMapper indicatorMapper;
    @Mock
    private AiModelGateway gateway;

    private IndicatorPromptService service;

    @BeforeEach
    void setUp() {
        service = new IndicatorPromptServiceImpl(indicatorMapper, gateway);
    }

    @Test
    @DisplayName("提示词为空时按指标信息调用模型生成并清洗输出")
    void shouldGeneratePromptWhenInputEmpty() {
        BizIndicator indicator = indicator(11L, "IMPL-A01", "项目名称");
        when(indicatorMapper.selectById(11L)).thenReturn(indicator);
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(eq(AiChatScene.INDICATOR), anyString(), anyString()))
                .thenReturn(chat("```\n“请提取实施方案中项目名称为建设项目的全称，并注明材料出处。”\n```"));
        IndicatorPromptPolishRequest request = new IndicatorPromptPolishRequest();
        request.setPromptExtract("  ");
        request.setName("项目名称（页面值）");
        request.setFragmentMode("KB");

        String result = service.beautify(11L, request);

        assertThat(result).isEqualTo("请提取实施方案中项目名称为建设项目的全称，并注明材料出处。");
        ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
        verify(gateway).chat(eq(AiChatScene.INDICATOR), anyString(), userPrompt.capture());
        assertThat(userPrompt.getValue())
                .contains("项目名称（页面值）")
                .contains("知识库检索")
                .contains("（空，请根据指标信息生成）");
    }

    @Test
    @DisplayName("已有提示词时作为上下文传入模型进行美化")
    void shouldPolishExistingPrompt() {
        BizIndicator indicator = indicator(12L, "IMPL-A02", "项目总投资");
        when(indicatorMapper.selectById(12L)).thenReturn(indicator);
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(eq(AiChatScene.INDICATOR), anyString(), anyString()))
                .thenReturn(chat("提取项目总投资金额，单位为万元，取实施方案总投资估算表数据。"));
        IndicatorPromptPolishRequest request = new IndicatorPromptPolishRequest();
        request.setPromptExtract("提取总投资");

        String result = service.beautify(12L, request);

        assertThat(result).contains("项目总投资金额");
        ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
        verify(gateway).chat(eq(AiChatScene.INDICATOR), anyString(), userPrompt.capture());
        assertThat(userPrompt.getValue())
                .contains("指标名称：项目总投资")
                .contains("当前提示词：提取总投资");
    }

    @Test
    @DisplayName("模型未接入时直接提示失败，不使用本地模板兜底")
    void shouldFailWhenModelNotConfigured() {
        BizIndicator indicator = indicator(11L, "IMPL-A01", "项目名称");
        when(indicatorMapper.selectById(11L)).thenReturn(indicator);
        when(gateway.isConfigured()).thenReturn(false);

        assertThatThrownBy(() -> service.beautify(11L, new IndicatorPromptPolishRequest()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("AI 美化失败")
                .hasMessageContaining("未接入模型");
        verify(gateway, never()).chat(any(AiChatScene.class), anyString(), anyString());
    }

    @Test
    @DisplayName("模型调用异常时直接提示失败")
    void shouldFailWhenModelThrows() {
        BizIndicator indicator = indicator(11L, "IMPL-A01", "项目名称");
        when(indicatorMapper.selectById(11L)).thenReturn(indicator);
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(eq(AiChatScene.INDICATOR), anyString(), anyString()))
                .thenThrow(new AiModelException(AiModelException.UNAVAILABLE, "模型服务不可用", true, null));

        assertThatThrownBy(() -> service.beautify(11L, new IndicatorPromptPolishRequest()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("AI 美化失败")
                .hasMessageContaining("模型服务不可用");
    }

    @Test
    @DisplayName("模型返回空内容时提示失败")
    void shouldFailWhenModelReturnsBlank() {
        BizIndicator indicator = indicator(11L, "IMPL-A01", "项目名称");
        when(indicatorMapper.selectById(11L)).thenReturn(indicator);
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(eq(AiChatScene.INDICATOR), anyString(), anyString()))
                .thenReturn(chat("   "));

        assertThatThrownBy(() -> service.beautify(11L, new IndicatorPromptPolishRequest()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未返回有效内容");
    }

    @Test
    @DisplayName("SQL 指标不支持 AI 美化提示词")
    void shouldRejectSqlIndicator() {
        BizIndicator indicator = indicator(13L, "UNIT-D05", "项目建设状态");
        indicator.setExtractMode(BizIndicator.MODE_SQL);
        when(indicatorMapper.selectById(13L)).thenReturn(indicator);

        assertThatThrownBy(() -> service.beautify(13L, new IndicatorPromptPolishRequest()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仅大模型提取方式");
        verify(gateway, never()).isConfigured();
    }

    private AiChatResult chat(String content) {
        return new AiChatResult(AiChatScene.INDICATOR.name(), "Qwen3.5", content, "",
                100, 50, 0, 150, 0, 200L);
    }

    private BizIndicator indicator(Long id, String code, String name) {
        BizIndicator indicator = new BizIndicator();
        indicator.setId(id);
        indicator.setCode(code);
        indicator.setName(name);
        indicator.setDocName("《实施方案》");
        indicator.setExtractMode(BizIndicator.MODE_LLM);
        indicator.setFragmentMode(BizIndicator.FRAGMENT_MODE_KB);
        return indicator;
    }
}
