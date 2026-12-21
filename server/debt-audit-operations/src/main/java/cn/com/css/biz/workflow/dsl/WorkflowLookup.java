package cn.com.css.biz.workflow.dsl;

/**
 * 子流程定义查询：用于校验子流程引用与执行时加载子流程。
 */
@FunctionalInterface
public interface WorkflowLookup {

    WorkflowDefinition find(Long workflowId);
}
