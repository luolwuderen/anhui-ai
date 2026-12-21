package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.service.KbService;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * 知识入库节点：把上游解析正文回填知识库（{@link KbService#backfillFromParse}），
 * 入参带 projectId 时优先落该项目的项目级知识库，无项目库时回落全局「项目知识库」，
 * 按现行切片策略自动切片并建索引。
 *
 * <p>缺少正文或回填失败时只标注 indexed=false 与失败原因，不生成占位文档。
 */
@Component
public class RagIndexNodeHandler implements WorkflowNodeHandler {

    private final KbService kbService;

    public RagIndexNodeHandler(KbService kbService) {
        this.kbService = kbService;
    }

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.RAG);
    }

    @Override
    public String label() {
        return "向量化入库";
    }

    @Override
    public String description() {
        return "把解析正文切片回填到知识库，供后续检索引用";
    }

    @Override
    public Set<String> consumes() {
        return Set.of("text");
    }

    @Override
    public Set<String> produces() {
        return Set.of("docId");
    }

    @Override
    public String defaultPolicy() {
        return WorkflowNodePolicies.SKIP;
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        String text = NodeSupport.firstText(input, "text", "content", "ocrText");
        if (text == null) {
            return skipped(output, "入参缺少正文，未回填知识库（请先执行解析节点）");
        }
        String fileName = NodeSupport.firstText(input, "fileName", "docName");
        if (fileName == null) {
            fileName = (node.getName() == null ? "流程材料" : node.getName()) + "-解析产物.txt";
        }
        Integer pageCount = NodeSupport.intValue(input.get("pageCount"), 0);
        Long projectId = NodeSupport.longValue(input.get("projectId"));
        try {
            BizKbDoc doc = kbService.backfillFromParse(fileName, pageCount, text, projectId);
            output.put("indexed", true);
            output.put("degraded", false);
            output.put("docId", doc.getId());
            output.put("docName", doc.getDocName());
            output.put("libId", doc.getLibId());
            output.put("chunkCount", doc.getChunkCount());
            output.put("charCount", text.length());
            putIfPresent(output, "sliceSource", doc.getSliceSource());
            putIfPresent(output, "indexMethod", doc.getIndexMethod());
            output.put("message", "正文已回填知识库《" + doc.getDocName() + "》并切片 "
                    + (doc.getChunkCount() == null ? 0 : doc.getChunkCount()) + " 段");
        } catch (RuntimeException e) {
            output.put("indexed", false);
            output.put("degraded", true);
            output.put("message", "知识库回填失败：" + e.getMessage());
        }
        return output;
    }

    private Map<String, Object> skipped(Map<String, Object> output, String reason) {
        output.put("indexed", false);
        output.put("degraded", true);
        output.put("message", reason);
        return output;
    }

    private void putIfPresent(Map<String, Object> target, String key, Object value) {
        String text = NodeSupport.text(value);
        if (text != null) {
            target.put(key, text);
        }
    }
}
