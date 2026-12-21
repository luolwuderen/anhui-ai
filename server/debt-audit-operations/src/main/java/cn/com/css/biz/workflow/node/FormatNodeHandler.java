package cn.com.css.biz.workflow.node;

import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 材料格式归一节点：按扩展名归类文件类型并给出解析路由（PDF 扫描件走 OCR、文本层 PDF 走 TEXT_LAYER），
 * 扩展名无法识别时标注 UNKNOWN 并提示人工指定，不猜测格式。
 */
@Component
public class FormatNodeHandler implements WorkflowNodeHandler {

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.FORMAT);
    }

    @Override
    public String label() {
        return "多格式兼容";
    }

    @Override
    public String description() {
        return "按扩展名归类材料类型并给出解析路由（扫描件 PDF 走 OCR、文本层 PDF 走文本解析）";
    }

    @Override
    public Set<String> produces() {
        return Set.of("files");
    }

    @Override
    public String defaultPolicy() {
        return WorkflowNodePolicies.SKIP;
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        List<Map<String, Object>> files = NodeSupport.files(input);
        List<String> unknown = new ArrayList<>();
        List<Map<String, Object>> normalized = new ArrayList<>(files.size());
        for (Map<String, Object> file : files) {
            Map<String, Object> item = new LinkedHashMap<>(file);
            if (NodeSupport.FILE_UNKNOWN.equals(item.get("fileType"))) {
                unknown.add(String.valueOf(item.get("fileName")));
            }
            normalized.add(item);
        }
        output.put("files", normalized);
        output.put("fileCount", normalized.size());
        output.put("unknownCount", unknown.size());
        if (!unknown.isEmpty()) {
            output.put("degraded", true);
            output.put("message", "以下材料无法按扩展名识别格式，需人工指定文件类型：" + String.join("、", unknown));
        } else if (normalized.isEmpty()) {
            output.put("degraded", true);
            output.put("message", "入参未提供材料文件，格式归一为空");
        } else {
            output.put("degraded", false);
            output.put("message", "已归一 " + normalized.size() + " 个材料的类型与解析路由");
        }
        return output;
    }
}
