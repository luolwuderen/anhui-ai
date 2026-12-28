package cn.com.css.biz.workflow.node;

import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * 模板转换节点：用上下游上下文变量渲染文本，输出 text/content。
 * 仅做占位符替换，不执行表达式或任意代码。
 */
@Component
public class TemplateNodeHandler implements WorkflowNodeHandler {

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.TEMPLATE);
    }

    @Override
    public String label() {
        return "模板转换";
    }

    @Override
    public String description() {
        return "将上游变量按 {{变量名}} 填充到文本、JSON 或报告片段模板中，输出 text";
    }

    @Override
    public Set<String> produces() {
        return Set.of("text", "content", "textTruncated");
    }

    @Override
    public String defaultPolicy() {
        return WorkflowNodePolicies.FAIL_FAST;
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input,
                                       Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        String template = NodeSupport.config(node, "template");
        if (template == null) {
            template = NodeSupport.firstText(input, "template");
        }
        if (template == null) {
            template = "";
        }
        String rendered = WorkflowTemplates.render(template, input == null ? Map.of() : input);
        String truncated = NodeSupport.truncate(rendered, NodeSupport.MAX_TEXT_CHARS);
        output.put("text", truncated);
        output.put("content", truncated);
        output.put("textTruncated", rendered.length() > NodeSupport.MAX_TEXT_CHARS);
        return output;
    }
}
