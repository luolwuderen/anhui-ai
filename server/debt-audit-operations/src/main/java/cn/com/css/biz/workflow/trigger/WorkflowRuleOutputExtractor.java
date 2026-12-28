package cn.com.css.biz.workflow.trigger;

import cn.com.css.biz.dto.ExecutedRuleResult;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 从工作流/Dify 节点输出中提取真实执行的规则明细。
 *
 * <p>兼容内部规则节点的 {@code rules}、Dify S1 工作流的 {@code items}，
 * 以及 {@code projects[i].rules/items}、{@code difyOutput} 嵌套输出。
 * 找不到规则数组时返回 {@code null}，由审核项工厂决定是否降级为标准模板；
 * 找到但为空数组时返回空集合，表示流程确实未执行规则。
 */
final class WorkflowRuleOutputExtractor {

    private static final int MAX_DEPTH = 6;
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private WorkflowRuleOutputExtractor() {
    }

    static List<ExecutedRuleResult> extract(Map<String, Object> output, Long projectId) {
        if (output == null || output.isEmpty()) {
            return null;
        }
        List<?> rawRules = locateForProject(output, projectId);
        if (rawRules == null) {
            rawRules = findRuleList(output, 0);
        }
        if (rawRules == null) {
            return null;
        }
        List<ExecutedRuleResult> results = new ArrayList<>();
        for (Object entry : rawRules) {
            if (!(entry instanceof Map<?, ?> map)) {
                continue;
            }
            ExecutedRuleResult result = toResult(map);
            if (result != null) {
                results.add(result);
            }
        }
        return results;
    }

    @SuppressWarnings("unchecked")
    private static List<?> locateForProject(Map<String, Object> output, Long projectId) {
        Object projects = output.get("projects");
        if (!(projects instanceof List<?> list)) {
            return null;
        }
        for (Object entry : list) {
            if (!(entry instanceof Map<?, ?> rawProject)) {
                continue;
            }
            if (projectId != null && !projectId.equals(asLong(rawProject.get("projectId")))) {
                continue;
            }
            if (rawProject.get("rules") instanceof List<?> rules) {
                return rules;
            }
            List<?> rules = ruleList(rawProject.get("items"));
            if (rules != null) {
                return rules;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static List<?> findRuleList(Object node, int depth) {
        if (node == null || depth > MAX_DEPTH) {
            return null;
        }
        if (node instanceof String text) {
            Object parsed = parseJsonText(text);
            return parsed == null ? null : findRuleList(parsed, depth + 1);
        }
        List<?> direct = ruleList(node);
        if (direct != null) {
            return direct;
        }
        if (node instanceof Map<?, ?> map) {
            // rules 是明确的规则数组字段，即使为空也代表流程实际执行了 0 条规则。
            if (map.get("rules") instanceof List<?> rules) {
                return rules;
            }
            if (map.get("rules_json") instanceof String rulesJson) {
                List<?> parsedRules = parseRuleListJson(rulesJson);
                if (parsedRules != null) {
                    return parsedRules;
                }
            }
            // 优先常见业务字段，避免递归到 checks 等嵌套明细。
            for (String key : List.of("items", "items_json", "difyOutput", "output", "output_json",
                    "report_json", "data", "outputs", "outputs_json")) {
                Object child = map.get(key);
                List<?> found = findRuleList(child, depth + 1);
                if (found != null) {
                    return found;
                }
            }
            for (Object value : map.values()) {
                if (value instanceof Map<?, ?> || value instanceof List<?>) {
                    List<?> found = findRuleList(value, depth + 1);
                    if (found != null) {
                        return found;
                    }
                }
            }
        } else if (node instanceof List<?> list) {
            for (Object child : list) {
                List<?> found = findRuleList(child, depth + 1);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static Object parseJsonText(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.length() < 2 || (trimmed.charAt(0) != '[' && trimmed.charAt(0) != '{')) {
            return null;
        }
        try {
            return OBJECT_MAPPER.readValue(trimmed, Object.class);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static List<?> parseRuleListJson(String text) {
        Object parsed = parseJsonText(text);
        return parsed instanceof List<?> list ? ruleList(list) : null;
    }

    private static List<?> ruleList(Object value) {
        if (!(value instanceof List<?> list) || list.isEmpty()) {
            return null;
        }
        boolean ruleLike = false;
        for (Object entry : list) {
            if (entry instanceof Map<?, ?> map && looksLikeRule(map)) {
                ruleLike = true;
                break;
            }
        }
        return ruleLike ? list : null;
    }

    private static boolean looksLikeRule(Map<?, ?> map) {
        return (hasText(map.get("ruleCode")) || hasText(map.get("code")))
                && (hasText(map.get("conclusion")) || hasText(map.get("status")) || hasText(map.get("result")));
    }

    private static ExecutedRuleResult toResult(Map<?, ?> map) {
        String code = firstText(map.get("ruleCode"), map.get("code"), map.get("rule_code"));
        String conclusion = firstText(map.get("conclusion"), map.get("result"), map.get("status"));
        if (code == null && conclusion == null) {
            return null;
        }
        Long ruleId = asLong(firstNonNull(map.get("ruleId"), map.get("id"), map.get("rule_id")));
        return new ExecutedRuleResult(
                ruleId,
                code,
                firstText(map.get("ruleName"), map.get("name"), map.get("rule_name")),
                firstText(map.get("dimension"), map.get("dimensionL1"), map.get("l1"), map.get("category")),
                firstText(map.get("ruleDesc"), map.get("reviewStandard"), map.get("description"),
                        map.get("ruleDescription")),
                conclusion,
                firstText(map.get("riskLevel"), map.get("risk_level")),
                firstText(map.get("basis"), map.get("message"), map.get("reason"), map.get("aiBasis"),
                        map.get("summary")),
                firstText(map.get("summary"), map.get("aiSummary")),
                toStringList(firstNonNull(map.get("missingVariables"), map.get("missing_variables"))),
                firstText(map.get("locationFile"), map.get("file"), map.get("sourceDoc")),
                firstText(map.get("locationField"), map.get("field"), map.get("sourcePage"))
        );
    }

    private static List<String> toStringList(Object value) {
        if (!(value instanceof List<?> list)) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (Object item : list) {
            if (item != null && !item.toString().isBlank()) {
                result.add(item.toString().trim());
            }
        }
        return result;
    }

    private static Long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static Object firstNonNull(Object... values) {
        if (values == null) {
            return null;
        }
        for (Object value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private static String firstText(Object... values) {
        Object value = firstNonNull(values);
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    private static boolean hasText(Object value) {
        return value != null && !value.toString().isBlank();
    }
}
