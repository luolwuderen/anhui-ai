package cn.com.css.biz.workflow.dsl;

import java.util.Locale;

/**
 * 节点失败策略：
 * ABORT 终止流程并标记失败；RETRY 重试后仍失败则终止；
 * SKIP 跳过该节点及其下游；CONTINUE 记录失败并继续执行下游。
 */
public enum WorkflowFailStrategy {
    ABORT,
    RETRY,
    SKIP,
    CONTINUE;

    public static WorkflowFailStrategy parse(String value, WorkflowFailStrategy fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
