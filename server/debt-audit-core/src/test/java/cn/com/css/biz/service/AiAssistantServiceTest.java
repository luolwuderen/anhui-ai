package cn.com.css.biz.service;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.dto.AiAssistantRequest;
import cn.com.css.biz.dto.AiAssistantVO;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.mapper.BizAiPromptMapper;
import cn.com.css.biz.service.impl.AiAssistantServiceImpl;
import cn.com.css.biz.service.impl.AiPromptServiceImpl;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.mapper.SysDictItemMapper;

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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class AiAssistantServiceTest {

    @Mock
    private KbService kbService;
    @Mock
    private AiModelGateway gateway;
    @Mock
    private BizAiPromptMapper promptMapper;
    @Mock
    private SysDictItemMapper dictItemMapper;

    private AiAssistantService service;

    @BeforeEach
    void setUp() {
        service = new AiAssistantServiceImpl(kbService, gateway, new AiPromptServiceImpl(promptMapper, dictItemMapper));
    }

    @Test
    @DisplayName("接入模型时基于检索片段生成答案并标注引用")
    void shouldAnswerWithModel() {
        when(kbService.search(eq("覆盖倍数是多少"), isNull(), any())).thenReturn(List.of(citation()));
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(eq(AiChatScene.QA), anyString(), anyString()))
                .thenReturn(new AiChatResult("QA", "qwen3.5-fast", "覆盖倍数为 1.26 [1]。", null,
                        120, 30, 0, 150, 0, 800L));

        AiAssistantVO vo = service.ask(request("覆盖倍数是多少"));

        assertThat(vo.getMethod()).isEqualTo(AiAssistantService.METHOD_MODEL);
        assertThat(vo.getAnswer()).contains("1.26");
        assertThat(vo.getModel()).isEqualTo("qwen3.5-fast");
        assertThat(vo.isDegraded()).isFalse();
        assertThat(vo.getNotice()).isNull();
        assertThat(vo.getCitations()).hasSize(1);
        assertThat(vo.getTopScore()).isEqualTo(0.92);
        ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
        verify(gateway).chat(eq(AiChatScene.QA), anyString(), userPrompt.capture());
        assertThat(userPrompt.getValue()).contains("财务评估报告.pdf").contains("第 7 页").contains("覆盖倍数");
    }

    @Test
    @DisplayName("未接入模型时仅返回检索片段并标注原因")
    void shouldDegradeWhenModelNotConfigured() {
        when(kbService.search(eq("覆盖倍数是多少"), isNull(), any())).thenReturn(List.of(citation()));
        when(gateway.isConfigured()).thenReturn(false);

        AiAssistantVO vo = service.ask(request("覆盖倍数是多少"));

        assertThat(vo.getMethod()).isEqualTo(AiAssistantService.METHOD_RETRIEVAL);
        assertThat(vo.getAnswer()).isNull();
        assertThat(vo.getModel()).isNull();
        assertThat(vo.isDegraded()).isTrue();
        assertThat(vo.getNotice()).contains("未接入模型");
        assertThat(vo.getCitations()).hasSize(1);
        verify(gateway, never()).chat(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("知识库无召回时不调用模型，提示补充材料")
    void shouldNotCallModelWhenNoCitations() {
        when(kbService.search(eq("覆盖倍数是多少"), isNull(), any())).thenReturn(List.of());
        when(gateway.isConfigured()).thenReturn(true);

        AiAssistantVO vo = service.ask(request("覆盖倍数是多少"));

        assertThat(vo.getAnswer()).isNull();
        assertThat(vo.getTopScore()).isNull();
        assertThat(vo.isDegraded()).isTrue();
        assertThat(vo.getNotice()).contains("未检索到相关内容");
        verify(gateway, never()).chat(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("模型调用失败时降级返回检索片段且不伪造答案")
    void shouldDegradeWhenModelFails() {
        when(kbService.search(eq("覆盖倍数是多少"), isNull(), any())).thenReturn(List.of(citation()));
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(eq(AiChatScene.QA), anyString(), anyString()))
                .thenThrow(new IllegalStateException("模型日配额已耗尽"));

        AiAssistantVO vo = service.ask(request("覆盖倍数是多少"));

        assertThat(vo.getAnswer()).isNull();
        assertThat(vo.getMethod()).isEqualTo(AiAssistantService.METHOD_RETRIEVAL);
        assertThat(vo.isDegraded()).isTrue();
        assertThat(vo.getNotice()).contains("模型调用失败").contains("配额");
        assertThat(vo.getCitations()).hasSize(1);
    }

    @Test
    @DisplayName("空提问直接提示")
    void shouldRejectBlankQuery() {
        assertThatThrownBy(() -> service.ask(request("  ")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请输入提问内容");
        verify(kbService, never()).search(anyString(), anyLong(), any());
    }

    private AiAssistantRequest request(String query) {
        AiAssistantRequest request = new AiAssistantRequest();
        request.setQuery(query);
        return request;
    }

    private KbSearchResultVO citation() {
        KbSearchResultVO vo = new KbSearchResultVO();
        vo.setDocId(5L);
        vo.setDocName("财务评估报告.pdf");
        vo.setLibName("项目知识库");
        vo.setPageNo(7);
        vo.setSection("四、覆盖倍数");
        vo.setContent("经测算，项目本息覆盖倍数为 1.26，高于监管参考线 1.2。");
        vo.setScore(0.92);
        vo.setKeywordScore(1.0);
        vo.setMethod(KbService.METHOD_KEYWORD);
        return vo;
    }
}
