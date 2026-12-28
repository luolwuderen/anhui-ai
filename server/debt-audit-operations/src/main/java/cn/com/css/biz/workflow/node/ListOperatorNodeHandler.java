package cn.com.css.biz.workflow.node;

import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import cn.com.css.common.exception.BizException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 列表操作节点：对上游数组执行取值、计数、拼接和截取，输出 listResult/listCount。
 */
@Component
public class ListOperatorNodeHandler implements WorkflowNodeHandler {

    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 1_000;

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.LIST_OPERATOR);
    }

    @Override
    public String label() {
        return "列表操作";
    }

    @Override
    public String description() {
        return "对数组取首/末项、计数、拼接文本或截取前 N 项，便于 HTTP、模板和输出节点使用";
    }

    @Override
    public Set<String> produces() {
        return Set.of("listResult", "listCount");
    }

    @Override
    public String defaultPolicy() {
        return WorkflowNodePolicies.FAIL_FAST;
    }

    @Override
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input,
                                       Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        String sourceKey = NodeSupport.config(node, "sourceKey");
        if (!StringUtils.hasText(sourceKey)) {
            sourceKey = "items";
        }
        String operation = NodeSupport.config(node, "operation");
        if (!StringUtils.hasText(operation)) {
            operation = "count";
        }
        operation = operation.trim().toLowerCase();

        Object rawList = input == null ? null : input.get(sourceKey);
        if (!(rawList instanceof List<?> list)) {
            throw new BizException("列表操作节点的来源字段「" + sourceKey + "」不是数组");
        }

        Object result;
        switch (operation) {
            case "first" -> result = list.isEmpty() ? null : list.get(0);
            case "last" -> result = list.isEmpty() ? null : list.get(list.size() - 1);
            case "count" -> result = list.size();
            case "join" -> {
                String separator = NodeSupport.config(node, "separator");
                if (separator == null) {
                    separator = ",";
                }
                StringBuilder builder = new StringBuilder();
                for (int i = 0; i < list.size(); i++) {
                    if (i > 0) {
                        builder.append(separator);
                    }
                    builder.append(list.get(i) == null ? "" : String.valueOf(list.get(i)));
                }
                result = builder.toString();
            }
            case "slice" -> {
                int limit = resolveLimit(node);
                result = list.size() <= limit ? list : list.subList(0, limit);
            }
            default -> throw new BizException("列表操作节点不支持的操作：" + operation);
        }

        output.put("listResult", result);
        output.put("listCount", list.size());
        return output;
    }

    private int resolveLimit(WorkflowNode node) {
        Integer configured = NodeSupport.configInt(node, "limit");
        if (configured == null) {
            return DEFAULT_LIMIT;
        }
        return Math.max(1, Math.min(MAX_LIMIT, configured));
    }
}
