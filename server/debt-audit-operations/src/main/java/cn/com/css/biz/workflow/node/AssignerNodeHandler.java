package cn.com.css.biz.workflow.node;

import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;
import cn.com.css.biz.workflow.dsl.WorkflowNodeTypes;
import cn.com.css.biz.workflow.engine.WorkflowNodeHandler;
import cn.com.css.common.exception.BizException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 变量赋值节点：把上游字段或默认值写入指定上下文变量，供后续节点、条件表达式和输出统一引用。
 */
@Component
public class AssignerNodeHandler implements WorkflowNodeHandler {

    private static final Pattern KEY_PATTERN = Pattern.compile("[A-Za-z_][\\w.-]{0,63}");
    private static final Set<String> RESERVED_KEYS = Set.of("nodeId", "depth", "branches");

    private final ObjectMapper objectMapper;

    public AssignerNodeHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Set<String> types() {
        return Set.of(WorkflowNodeTypes.ASSIGNER);
    }

    @Override
    public String label() {
        return "变量赋值";
    }

    @Override
    public String description() {
        return "将上游变量或默认值写入新的变量键，完成字段重命名、兜底和下游入参整理";
    }

    @Override
    public Set<String> produces() {
        return Set.of("assignedKeys");
    }

    @Override
    public String defaultPolicy() {
        return WorkflowNodePolicies.SKIP;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> handle(WorkflowNode node, Map<String, Object> input,
                                       Map<String, Object> context) {
        Map<String, Object> output = NodeSupport.passthrough(input);
        List<Object> rawBindings = readBindings(node);
        if (rawBindings.isEmpty()) {
            throw new BizException("变量赋值节点未配置赋值项（bindings）");
        }

        Set<String> assignedKeys = new LinkedHashSet<>();
        for (Object item : rawBindings) {
            if (!(item instanceof Map<?, ?> rawMap)) {
                throw new BizException("变量赋值项必须是对象：target/source/defaultValue");
            }
            Map<String, Object> binding = (Map<String, Object>) rawMap;
            String target = text(binding.get("target"));
            String source = text(binding.get("source"));
            if (target == null || !KEY_PATTERN.matcher(target).matches()) {
                throw new BizException("变量赋值目标键名不合法：" + target);
            }
            if (RESERVED_KEYS.contains(target)) {
                throw new BizException("变量赋值目标键为引擎保留字段，禁止覆盖：" + target);
            }

            Object value = null;
            boolean hasSource = StringUtils.hasText(source);
            if (hasSource) {
                if (!KEY_PATTERN.matcher(source).matches()) {
                    throw new BizException("变量赋值来源键名不合法：" + source);
                }
                value = input == null ? null : input.get(source);
            }
            if (isBlankValue(value) && binding.containsKey("defaultValue")) {
                Object defaultValue = binding.get("defaultValue");
                value = isBlankValue(defaultValue) ? null : defaultValue;
            }
            output.put(target, value);
            assignedKeys.add(target);
        }

        output.put("assignedKeys", new ArrayList<>(assignedKeys));
        return output;
    }

    private List<Object> readBindings(WorkflowNode node) {
        Object raw = node.getConfig() == null ? null : node.getConfig().get("bindings");
        if (raw instanceof List<?> list) {
            return new ArrayList<>(list);
        }
        if (raw instanceof String text && StringUtils.hasText(text)) {
            try {
                return objectMapper.readValue(text, new TypeReference<List<Object>>() {
                });
            } catch (Exception e) {
                throw new BizException("变量赋值 bindings 不是合法 JSON 数组：" + e.getMessage());
            }
        }
        return List.of();
    }

    private static boolean isBlankValue(Object value) {
        return value == null || value instanceof String text && text.isBlank();
    }

    private static String text(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }
}
