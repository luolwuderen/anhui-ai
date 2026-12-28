package cn.com.css.biz.workflow.node;

import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import cn.com.css.common.exception.BizException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 变量聚合器：按配置的来源键顺序选择第一个非空值，解决多分支/多来源变量统一引用问题。
 */
@Component
public class AggregatorNodeHandler implements WorkflowNodeHandler {

    private static final String DEFAULT_TARGET = "aggregatedValue";

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.AGGREGATOR);
    }

    @Override
    public String label() {
        return "变量聚合器";
    }

    @Override
    public String description() {
        return "按顺序从多个上游变量中选择第一个非空值，输出统一变量供下游引用";
    }

    @Override
    public Set<String> produces() {
        return Set.of("aggregatedValue", "value", "aggregated", "aggregatedSource");
    }

    @Override
    public String defaultPolicy() {
        return WorkflowNodePolicies.SKIP;
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input,
                                       Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        List<String> sources = readSources(node);
        if (sources.isEmpty()) {
            throw new BizException("变量聚合器未配置来源变量（sources）");
        }

        String targetKey = resolveTargetKey(node);
        Map<String, Object> aggregated = new LinkedHashMap<>();
        Object selected = null;
        String selectedSource = null;

        for (String source : sources) {
            Object value = input == null ? null : input.get(source);
            if (value instanceof String text && text.isBlank()) {
                continue;
            }
            if (value != null) {
                aggregated.put(source, value);
                if (selectedSource == null) {
                    selected = value;
                    selectedSource = source;
                }
            }
        }

        if (selectedSource == null) {
            String defaultValue = NodeSupport.config(node, "defaultValue");
            if (StringUtils.hasText(defaultValue)) {
                selected = defaultValue;
                selectedSource = "defaultValue";
            }
        }

        output.put(targetKey, selected);
        output.put("value", selected);
        output.put("aggregated", aggregated);
        output.put("aggregatedSource", selectedSource);
        return output;
    }

    private List<String> readSources(WorkflowNode node) {
        Object raw = node.getConfig() == null ? null : node.getConfig().get("sources");
        if (raw instanceof List<?> list) {
            return list.stream().map(String::valueOf).map(String::trim).filter(StringUtils::hasText).toList();
        }
        return NodeSupport.tokens(raw == null ? NodeSupport.config(node, "sources") : String.valueOf(raw));
    }

    private String resolveTargetKey(WorkflowNode node) {
        String target = NodeSupport.config(node, "targetKey");
        if (!StringUtils.hasText(target)) {
            return DEFAULT_TARGET;
        }
        if (!target.matches("[A-Za-z_][\\w.-]{0,63}")) {
            throw new BizException("变量聚合器目标变量名不合法：" + target);
        }
        return target;
    }
}
