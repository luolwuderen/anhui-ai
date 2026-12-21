package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.service.KbService;
import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 项目知识库节点：为当前项目准备项目级知识库（{@link KbService#ensureProjectLib}），
 * 已有启用的项目库直接复用，没有则按项目名创建，保证下游「知识入库 / 向量化」落在项目库内。
 *
 * <p>缺少 projectId 或项目不存在时只标注 created=false 与原因，不改为全局库，也不补造库信息。
 */
@Component
public class ProjectKbNodeHandler implements WorkflowNodeHandler {

    private final KbService kbService;

    public ProjectKbNodeHandler(KbService kbService) {
        this.kbService = kbService;
    }

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.KB);
    }

    @Override
    public String label() {
        return "项目知识库";
    }

    @Override
    public String description() {
        return "按项目创建或复用项目级知识库，供后续解析回填与检索引用";
    }

    @Override
    public Set<String> consumes() {
        return Set.of("projectId");
    }

    @Override
    public Set<String> produces() {
        return Set.of("libId");
    }

    @Override
    public String defaultPolicy() {
        return WorkflowNodePolicies.SKIP;
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        Long projectId = NodeSupport.longValue(input.get("projectId"));
        if (projectId == null) {
            return skipped(output, "入参缺少 projectId，未创建项目知识库");
        }
        String libName = NodeSupport.config(node, "libName");
        try {
            KbService.ProjectLibResult result = kbService.ensureProjectLib(projectId, libName);
            BizKbLib lib = result.lib();
            Map<String, Object> info = new LinkedHashMap<>();
            info.put("id", lib.getId());
            info.put("name", lib.getName());
            info.put("scope", lib.getScope());
            info.put("projectId", lib.getProjectId());
            info.put("status", lib.getStatus());
            info.put("fileCount", lib.getFileCount());
            info.put("chunkCount", lib.getChunkCount());
            output.put("libId", lib.getId());
            output.put("libName", lib.getName());
            output.put("libScope", lib.getScope());
            output.put("libCreated", result.created());
            output.put("lib", info);
            output.put("degraded", false);
            output.put("message", (result.created() ? "已创建" : "已复用") + "项目知识库《" + lib.getName()
                    + "》（ID " + lib.getId() + "），当前文档 "
                    + (lib.getFileCount() == null ? 0 : lib.getFileCount()) + " 个、片段 "
                    + (lib.getChunkCount() == null ? 0 : lib.getChunkCount()) + " 段");
        } catch (RuntimeException e) {
            return skipped(output, "项目知识库准备失败：" + e.getMessage());
        }
        return output;
    }

    private Map<String, Object> skipped(Map<String, Object> output, String reason) {
        output.put("libCreated", false);
        output.put("degraded", true);
        output.put("message", reason);
        return output;
    }
}
