package cn.com.css.biz.workflow.node;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 工作流通用节点的模板变量替换：兼容 Dify 风格 {@code {{key}}} 与历史 AI 节点使用的 {@code {key}}。
 * 未命中的占位符原样保留，便于在执行追踪中发现变量名配置错误。
 */
final class WorkflowTemplates {

    private static final Pattern DOUBLE_BRACE = Pattern.compile("\\{\\{\\s*([\\w.-]+)\\s*}}");
    private static final Pattern SINGLE_BRACE = Pattern.compile("(?<!\\{)\\{\\s*([\\w.-]+)\\s*}(?!})");

    private WorkflowTemplates() {
    }

    static String render(String template, Map<String, Object> variables) {
        if (template == null || template.isEmpty() || variables == null || variables.isEmpty()) {
            return template;
        }
        String rendered = replace(DOUBLE_BRACE, template, variables);
        return replace(SINGLE_BRACE, rendered, variables);
    }

    private static String replace(Pattern pattern, String input, Map<String, Object> variables) {
        Matcher matcher = pattern.matcher(input);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            Object value = variables.get(key);
            String replacement = value == null ? matcher.group() : String.valueOf(value);
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}
