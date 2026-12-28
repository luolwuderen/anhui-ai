package cn.com.css.biz.workflow.node;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.service.KbService;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiNodeHandlerTest {

    @Mock
    private AiModelGateway gateway;
    @Mock
    private KbService kbService;

    @Test
    @DisplayName("LLM 节点使用配置的系统提示词调用模型网关")
    void usesConfiguredSystemPrompt() {
        AiNodeHandler handler = new AiNodeHandler(gateway, kbService, new ObjectMapper());
        when(gateway.isConfigured()).thenReturn(true);
        when(gateway.chat(eq(AiChatScene.QA), anyString(), anyString(), anyBoolean(), isNull()))
                .thenReturn(new AiChatResult("QA", "test-model", "结论", "", 10, 2, 0, 12, 0, 100));

        WorkflowNode node = new WorkflowNode();
        node.setName("LLM");
        node.setConfig(Map.of(
                "prompt", "请判断：{question}",
                "systemPrompt", "你是自定义审核助手"));

        Map<String, Object> output = handler.handle(node, Map.of("question", "材料是否完整"), Map.of());

        ArgumentCaptor<String> systemCaptor = ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(gateway).chat(eq(AiChatScene.QA), systemCaptor.capture(),
                anyString(), eq(false), isNull());
        assertThat(systemCaptor.getValue()).isEqualTo("你是自定义审核助手");
        assertThat(output.get("content")).isEqualTo("结论");
        assertThat(output.get("model")).isEqualTo("test-model");
    }
}
