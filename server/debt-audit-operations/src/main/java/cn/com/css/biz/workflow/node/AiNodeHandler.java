package cn.com.css.biz.workflow.node;

import cn.com.css.biz.ai.AiChatResult;
import cn.com.css.biz.ai.enums.AiChatScene;
import cn.com.css.biz.ai.AiModelGateway;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.service.KbService;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * AI 研判节点：提示词模板按上游入参替换变量，可按配置挂载知识库召回作为参考资料，
 * 再经 {@link AiModelGateway}（QA 场景）调用真实模型。
 *
 * <p>未接入模型通道、缺少提示词时节点直接失败并给出明确原因，不使用本地模板冒充模型结论；
 * 节点配置的模型编码仅作记录，实际模型由场景路由决定，输出中同时给出实际模型与差异说明。
 */
@Component
public class AiNodeHandler implements WorkflowNodeHandler {

    private static final String DEFAULT_SYSTEM_PROMPT = "你是财政评审中心的审核专家，请严格依据给定材料与参考资料作答，"
            + "依据不足时必须明确说明，禁止编造数据与政策条款。";
    private static final int KB_QUERY_CHARS = 200;
    private static final int DEFAULT_TOP_K = 5;

    private final AiModelGateway gateway;
    private final KbService kbService;
    private final ObjectMapper objectMapper;

    public AiNodeHandler(AiModelGateway gateway, KbService kbService, ObjectMapper objectMapper) {
        this.gateway = gateway;
        this.kbService = kbService;
        this.objectMapper = objectMapper;
    }

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.AI);
    }

    @Override
    public String label() {
        return "LLM 模型调用";
    }

    @Override
    public String description() {
        return "调用大语言模型处理提示词与上下文变量，可挂载知识库召回作为参考资料";
    }

    @Override
    public Set<String> produces() {
        return Set.of("content");
    }

    @Override
    public String defaultPolicy() {
        return WorkflowNodePolicies.RETRY;
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        String template = NodeSupport.config(node, "prompt");
        if (template == null) {
            template = NodeSupport.firstText(input, "prompt", "question", "query");
        }
        if (template == null) {
            return degraded(output, "AI 节点「" + node.getName() + "」未配置提示词模板（prompt），未执行模型调用");
        }
        if (!gateway.isConfigured()) {
            return degraded(output, "AI 节点「" + node.getName()
                    + "」未接入模型通道（app.ai 未配置或全部模型不可用），未执行模型调用");
        }

        Map<String, Object> variables = new LinkedHashMap<>(input);
        variables.put("nodeName", node.getName());
        variables.put("workflowName", context == null ? null : context.get("workflowName"));
        String user = render(template, variables);

        List<Map<String, Object>> references = new ArrayList<>();
        String knowledgeBase = NodeSupport.config(node, "knowledgeBase");
        if (knowledgeBase != null) {
            Long libId = NodeSupport.resolveLibId(kbService, knowledgeBase);
            Integer configuredTopK = NodeSupport.configInt(node, "topK");
            int topK = Math.min(Math.max(configuredTopK == null ? DEFAULT_TOP_K : configuredTopK, 1), 20);
            String query = NodeSupport.truncate(template, KB_QUERY_CHARS);
            List<KbSearchResultVO> hits = kbService.search(query, libId, topK);
            StringBuilder reference = new StringBuilder();
            for (KbSearchResultVO hit : hits) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("docName", hit.getDocName());
                item.put("pageNo", hit.getPageNo());
                item.put("section", hit.getSection());
                item.put("method", hit.getMethod());
                item.put("content", NodeSupport.preview(hit.getContent()));
                references.add(item);
                reference.append("【").append(hit.getDocName())
                        .append(hit.getPageNo() == null ? "" : " 第" + hit.getPageNo() + "页")
                        .append("】").append(hit.getContent()).append("\n");
            }
            if (!reference.isEmpty()) {
                user = user + "\n\n参考资料：\n" + NodeSupport.truncate(reference.toString(), 8_000);
            }
            output.put("references", references);
            output.put("referenceCount", references.size());
        }

        String configuredSystemPrompt = NodeSupport.config(node, "systemPrompt");
        String systemPrompt = configuredSystemPrompt == null ? DEFAULT_SYSTEM_PROMPT : configuredSystemPrompt;
        AiChatResult chat = gateway.chat(AiChatScene.QA, systemPrompt, user, false,
                NodeSupport.longValue(input.get("projectId")));
        String content = chat.content() == null ? "" : chat.content();
        output.put("content", NodeSupport.truncate(content, NodeSupport.MAX_TEXT_CHARS));
        output.put("contentTruncated", content.length() > NodeSupport.MAX_TEXT_CHARS);
        output.put("model", chat.model());
        output.put("promptTokens", chat.promptTokens());
        output.put("completionTokens", chat.completionTokens());
        output.put("totalTokens", chat.totalTokens());
        output.put("latencyMs", chat.latencyMs());
        output.put("degraded", chat.degraded());
        String requestedModel = NodeSupport.config(node, "model");
        if (requestedModel != null) {
            output.put("requestedModel", requestedModel);
            output.put("message", requestedModel.equalsIgnoreCase(chat.model())
                    ? "已按节点配置模型调用：" + requestedModel
                    : "节点配置模型 " + requestedModel + " 不作为强制路由，实际由 QA 场景路由到 " + chat.model());
        }
        Map<String, Object> json = parseJson(content);
        if (json != null) {
            output.put("json", json);
        }
        return output;
    }

    private Map<String, Object> degraded(Map<String, Object> output, String reason) {
        output.put("content", "");
        output.put("degraded", true);
        output.put("message", reason);
        return output;
    }

    /** 按 {变量} 替换提示词，未提供的变量原样保留，便于在节点追踪中定位缺失入参。 */
    private String render(String template, Map<String, Object> variables) {
        String rendered = template;
        for (Map.Entry<String, Object> entry : variables.entrySet()) {
            String value = NodeSupport.text(entry.getValue());
            if (entry.getKey() == null || value == null) {
                continue;
            }
            rendered = rendered.replace("{" + entry.getKey() + "}", value);
        }
        return rendered;
    }

    private Map<String, Object> parseJson(String content) {
        String trimmed = content == null ? "" : content.trim();
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            return null;
        }
        try {
            return objectMapper.readValue(trimmed, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            return null;
        }
    }
}
