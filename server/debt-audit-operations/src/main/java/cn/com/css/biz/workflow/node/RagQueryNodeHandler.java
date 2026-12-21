package cn.com.css.biz.workflow.node;

import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.service.KbService;
import cn.com.css.biz.service.KbVisibilityService;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import cn.com.css.common.exception.BizException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 知识检索节点：按入参 query 走知识库混合检索（向量 0.7 + 关键词 0.3），返回带出处与检索方式的片段。
 *
 * <p>缺少查询内容属于节点配置错误，直接失败；知识库不可访问或未召回时输出空片段并标注原因，
 * 检索方式沿用知识库返回的 HYBRID / VECTOR / KEYWORD 标注，不伪造相似度。
 */
@Component
public class RagQueryNodeHandler implements WorkflowNodeHandler {

    /** 片段汇总为下游上下文的字符上限 */
    private static final int CONTEXT_CHARS = 4_000;
    /** 单条片段写入追踪的字符上限 */
    private static final int FRAGMENT_CHARS = 1_000;
    /** 检索词最大长度，避免把整份材料正文作为查询 */
    private static final int QUERY_CHARS = 500;
    private static final int DEFAULT_TOP_K = 5;

    private final KbService kbService;

    public RagQueryNodeHandler(KbService kbService) {
        this.kbService = kbService;
    }

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.RAG_QUERY);
    }

    @Override
    public String label() {
        return "RAG 检索增强";
    }

    @Override
    public String description() {
        return "按查询内容检索知识库片段并合并为上下文，供规则、AI 与复核引用";
    }

    @Override
    public Set<String> produces() {
        return Set.of("context");
    }

    @Override
    public String defaultPolicy() {
        return WorkflowNodePolicies.SKIP;
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        String query = resolveQuery(input);
        if (query == null) {
            return degraded(output, null, 0,
                    "知识检索节点「" + node.getName() + "」缺少查询内容"
                            + "（query / question / projectName / fileName / text），未执行检索");
        }
        String searchQuery = NodeSupport.truncate(query, QUERY_CHARS);
        Integer configuredTopK = NodeSupport.configInt(node, "topK");
        int topK = Math.min(Math.max(configuredTopK == null ? DEFAULT_TOP_K : configuredTopK, 1), 20);

        String knowledgeScopeConfig = NodeSupport.config(node, "knowledgeScope");
        String knowledgeBase = NodeSupport.config(node, "knowledgeBase");
        boolean projectScoped = KbVisibilityService.SCOPE_PROJECT.equalsIgnoreCase(knowledgeScopeConfig)
                || (knowledgeScopeConfig == null
                    && KbVisibilityService.SCOPE_PROJECT.equalsIgnoreCase(knowledgeBase));
        Long projectId = NodeSupport.longValue(input.get("projectId"));

        List<KbSearchResultVO> hits;
        String scope;
        Long scopeLibId = null;
        String scopeLibName = null;
        try {
            if (projectScoped) {
                output.put("knowledgeScope", KbVisibilityService.SCOPE_PROJECT);
                if (projectId == null) {
                    return degraded(output, searchQuery, topK,
                            "项目知识检索缺少 projectId，未执行检索；不会改为全局库检索");
                }
                KbService.ProjectSearchResult projectResult =
                        kbService.searchProject(searchQuery, projectId, topK);
                if (projectResult.lib() == null) {
                    return degraded(output, searchQuery, topK,
                            "当前项目未绑定启用的项目知识库；为避免跨项目检索，未回退全局库");
                }
                hits = projectResult.results();
                scope = KbVisibilityService.SCOPE_PROJECT;
                scopeLibId = projectResult.lib().getId();
                scopeLibName = projectResult.lib().getName();
            } else {
                Long libId = knowledgeBase == null
                        ? null : NodeSupport.resolveLibId(kbService, knowledgeBase);
                hits = kbService.search(searchQuery, libId, topK);
                scope = KbVisibilityService.SCOPE_GLOBAL;
                scopeLibId = libId;
            }
        } catch (BizException e) {
            return degraded(output, searchQuery, topK, "知识库检索未执行：" + e.getMessage());
        }
        output.put("knowledgeScope", scope);
        if (scopeLibId != null) {
            output.put("knowledgeLibId", scopeLibId);
        }
        if (scopeLibName != null) {
            output.put("knowledgeLibName", scopeLibName);
        }
        List<Map<String, Object>> fragments = new ArrayList<>(hits.size());
        Set<String> methods = new LinkedHashSet<>();
        StringBuilder merged = new StringBuilder();
        for (KbSearchResultVO hit : hits) {
            Map<String, Object> fragment = new LinkedHashMap<>();
            fragment.put("docName", hit.getDocName());
            fragment.put("libName", hit.getLibName());
            fragment.put("pageNo", hit.getPageNo());
            fragment.put("section", hit.getSection());
            fragment.put("content", NodeSupport.truncate(hit.getContent(), FRAGMENT_CHARS));
            fragment.put("score", hit.getScore());
            fragment.put("method", hit.getMethod());
            fragments.add(fragment);
            if (hit.getMethod() != null) {
                methods.add(hit.getMethod());
            }
            String content = NodeSupport.text(hit.getContent());
            if (content != null && merged.length() < CONTEXT_CHARS) {
                if (merged.length() > 0) {
                    merged.append("\n");
                }
                merged.append(content);
            }
        }
        output.put("query", searchQuery);
        output.put("topK", topK);
        output.put("fragments", fragments);
        output.put("hitCount", fragments.size());
        output.put("retrievalMethod", methods.isEmpty() ? "NONE" : String.join("+", methods));
        if (fragments.isEmpty()) {
            output.put("degraded", true);
            output.put("message", "知识库未召回相关片段");
            return output;
        }
        output.put("context", NodeSupport.truncate(merged.toString(), CONTEXT_CHARS));
        output.put("degraded", false);
        output.put("message", "知识库召回 " + fragments.size() + " 段（检索方式 "
                + output.get("retrievalMethod") + "）");
        return output;
    }

    /**
     * 解析检索词：优先使用显式 query；流程 12 的接入节点只透传项目名/材料名，
     * 因此再按项目、材料和解析正文兜底，避免节点因缺少 query 直接空召回。
     */
    private String resolveQuery(Map<String, Object> input) {
        String explicit = NodeSupport.firstText(input, "query", "question", "keyword");
        if (explicit != null) {
            return explicit;
        }
        String projectName = NodeSupport.text(input.get("projectName"));
        String docName = NodeSupport.firstText(input, "fileName", "docName");
        if (projectName != null || docName != null) {
            return ((projectName == null ? "" : projectName)
                    + (projectName != null && docName != null ? " " : "")
                    + (docName == null ? "" : docName)).trim();
        }
        String material = NodeSupport.firstText(input, "text", "content");
        return material == null ? null : NodeSupport.truncate(material, QUERY_CHARS);
    }

    private Map<String, Object> degraded(Map<String, Object> output, String query, int topK, String reason) {
        if (query != null) {
            output.put("query", query);
        }
        if (topK > 0) {
            output.put("topK", topK);
        }
        output.put("fragments", List.of());
        output.put("hitCount", 0);
        output.put("retrievalMethod", "NONE");
        output.put("degraded", true);
        output.put("message", reason);
        return output;
    }
}
