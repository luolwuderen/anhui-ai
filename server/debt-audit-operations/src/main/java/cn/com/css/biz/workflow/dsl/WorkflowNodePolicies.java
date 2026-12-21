package cn.com.css.biz.workflow.dsl;

import java.util.Locale;
import java.util.Set;

/**
 * 步骤失败策略：与节点编排（参考流水线）口径一致。
 *
 * <ul>
 *   <li>FAIL_FAST：失败即终止整条流程（核心节点）；</li>
 *   <li>SKIP：失败仅记录轨迹，继续后续步骤（辅助节点）；</li>
 *   <li>RETRY：按节点最大重试次数重试，仍失败降级为跳过。</li>
 * </ul>
 */
public final class WorkflowNodePolicies {

    public static final String FAIL_FAST = "FAIL_FAST";
    public static final String SKIP = "SKIP";
    public static final String RETRY = "RETRY";

    public static final Set<String> ALL = Set.of(FAIL_FAST, SKIP, RETRY);

    private WorkflowNodePolicies() {
    }

    /** 解析策略：空白返回 null；非法值返回 null 由调用方决定回退。 */
    public static String parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return ALL.contains(normalized) ? normalized : null;
    }
}
