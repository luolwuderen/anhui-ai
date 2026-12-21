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
import cn.com.css.common.exception.BizException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 专家研判节点：先检索知识库中的政策条文、专家知识与历史案例片段，再让模型基于片段给出研判意见与引用。
 *
 * <p>未接入模型通道时只返回检索片段并标注「未生成研判意见」，不以检索结果冒充专家结论；
 * 检索不到片段时明确输出空引用，不编造引用来源。
 */
@Component
public class ExpertNodeHandler implements WorkflowNodeHandler {

    private static final String SYSTEM_PROMPT = "你是财政评审中心的资深审核专家，请仅依据给定的知识片段与项目材料给出研判意见，"
            + "逐条引用片段来源；依据不足时直接说明缺少哪些依据，禁止编造政策条款与数据。";
    private static final int QUERY_CHARS = 200;
    private static final int DEFAULT_TOP_K = 5;
    private static final int CONTEXT_CHARS = 6_000;

    /** 研判方式标注 */
    public static final String METHOD_LLM = "LLM";
    public static final String METHOD_RETRIEVAL_ONLY = "RETRIEVAL_ONLY";

    private final AiModelGateway gateway;
    private final KbService kbService;

    public ExpertNodeHandler(AiModelGateway gateway, KbService kbService) {
        this.gateway = gateway;
        this.kbService = kbService;
    }

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.EXPERT);
    }

    @Override
    public String label() {
        return "专家知识库";
    }

    @Override
    public String description() {
        return "检索专家知识并生成研判意见，未接入模型时如实标注仅返回检索片段";
    }

    @Override
    public Set<String> produces() {
        return Set.of("opinion");
    }

    @Override
    public String defaultPolicy() {
        return WorkflowNodePolicies.RETRY;
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        String query = NodeSupport.firstText(input, "query", "question", "keyword");
        if (query == null) {
            query = NodeSupport.truncate(NodeSupport.firstText(input, "text", "content"), QUERY_CHARS);
        }
        if (query == null) {
            Map<String, Object> output = NodeSupport.passthrough(input);
            output.put("citations", List.of());
            output.put("citationCount", 0);
            output.put("opinion", "");
            output.put("method", "NONE");
            output.put("degraded", true);
            output.put("message", "专家研判节点「" + node.getName() + "」缺少研判问题（入参 query / text），未执行研判");
            return output;
        }
        Map<String, Object> output = NodeSupport.passthrough(input);
        String knowledgeBase = NodeSupport.config(node, "knowledgeBase");
        Long libId = knowledgeBase == null ? null : NodeSupport.resolveLibId(kbService, knowledgeBase);
        Integer configuredTopK = NodeSupport.configInt(node, "topK");
        int topK = Math.min(Math.max(configuredTopK == null ? DEFAULT_TOP_K : configuredTopK, 1), 20);

        List<KbSearchResultVO> hits;
        try {
            hits = kbService.search(NodeSupport.truncate(query, QUERY_CHARS), libId, topK);
        } catch (BizException e) {
            output.put("query", query);
            output.put("citations", List.of());
            output.put("citationCount", 0);
            output.put("opinion", "");
            output.put("method", "NONE");
            output.put("degraded", true);
            output.put("message", "专家知识检索未执行：" + e.getMessage());
            return output;
        }

        List<Map<String, Object>> citations = new ArrayList<>(hits.size());
        StringBuilder knowledge = new StringBuilder();
        for (KbSearchResultVO hit : hits) {
            Map<String, Object> citation = new LinkedHashMap<>();
            citation.put("docName", hit.getDocName());
            citation.put("libName", hit.getLibName());
            citation.put("pageNo", hit.getPageNo());
            citation.put("section", hit.getSection());
            citation.put("score", hit.getScore());
            citation.put("method", hit.getMethod());
            citation.put("content", NodeSupport.preview(hit.getContent()));
            citations.add(citation);
            knowledge.append("【").append(hit.getDocName())
                    .append(hit.getPageNo() == null ? "" : " 第" + hit.getPageNo() + "页")
                    .append("】").append(hit.getContent()).append("\n");
        }
        output.put("query", query);
        output.put("citations", citations);
        output.put("citationCount", citations.size());

        if (!gateway.isConfigured()) {
            output.put("opinion", "");
            output.put("method", METHOD_RETRIEVAL_ONLY);
            output.put("degraded", true);
            output.put("message", "未接入模型通道，仅返回 " + citations.size() + " 条专家知识检索片段，未生成研判意见");
            return output;
        }
        String user = "研判问题：" + query + "\n\n知识片段：\n"
                + (knowledge.isEmpty() ? "（知识库未召回片段）" : NodeSupport.truncate(knowledge.toString(), CONTEXT_CHARS))
                + "\n\n请给出研判意见并标注引用的片段来源；片段不足以支撑结论时明确说明。";
        AiChatResult chat = gateway.chat(AiChatScene.QA, SYSTEM_PROMPT, user, false,
                NodeSupport.longValue(input.get("projectId")));
        String opinion = chat.content() == null ? "" : chat.content();
        output.put("opinion", NodeSupport.truncate(opinion, NodeSupport.MAX_TEXT_CHARS));
        output.put("method", METHOD_LLM);
        output.put("model", chat.model());
        output.put("totalTokens", chat.totalTokens());
        output.put("latencyMs", chat.latencyMs());
        output.put("degraded", chat.degraded() || citations.isEmpty());
        output.put("message", citations.isEmpty()
                ? "知识库未召回片段，研判意见缺少引用依据"
                : "专家研判完成，引用 " + citations.size() + " 条知识片段");
        return output;
    }
}
