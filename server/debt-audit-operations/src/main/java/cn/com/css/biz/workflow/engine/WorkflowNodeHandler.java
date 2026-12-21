package cn.com.css.biz.workflow.engine;

import cn.com.css.biz.workflow.dsl.WorkflowNode;
import cn.com.css.biz.workflow.dsl.WorkflowNodePolicies;

import java.util.Map;
import java.util.Set;

/**
 * 业务节点处理器扩展点：规则、AI、解析等节点接入真实服务时实现本接口并注册为 Bean。
 *
 * <p>除执行逻辑外，处理器还需声明节点编码、显示名、可消费/产出的上下文键与默认失败策略，
 * 供步骤编排的节点目录、依赖校验与执行引擎使用。声明必须与处理器实际读写的入参/出参一致，
 * 不得为通过校验而虚报。
 */
public interface WorkflowNodeHandler {

    /** 支持的节点类型 */
    Set<String> types();

    /**
     * 执行节点。
     *
     * @param node    节点定义
     * @param input   上游输出合并后的入参
     * @param context 执行上下文（流程名称、嵌套深度等）
     * @return 节点输出
     */
    Map<String, Object> handle(WorkflowNode node, Map<String, Object> input, Map<String, Object> context);

    /** 节点显示名，用于节点目录与步骤列表。 */
    default String label() {
        return types().stream().sorted().findFirst().orElse("");
    }

    /** 节点用途说明，用于步骤编排的节点目录。 */
    default String description() {
        return label();
    }

    /** 执行前必须存在的上下文键，缺失时步骤被跳过（声明为空表示无强制依赖）。 */
    default Set<String> consumes() {
        return Set.of();
    }

    /** 执行后写入的上下文键，用于依赖顺序校验与条件示例。 */
    default Set<String> produces() {
        return Set.of();
    }

    /** 步骤未显式配置失败策略时的默认策略。 */
    default String defaultPolicy() {
        return WorkflowNodePolicies.FAIL_FAST;
    }

    /** 条件执行钩子，默认始终启用；可基于节点配置或上下文判定跳过。 */
    default boolean enabled(WorkflowNode node, Map<String, Object> context) {
        return true;
    }
}
