package cn.com.css.biz.workflow.dsl;

import lombok.Data;

import java.util.Map;

/**
 * 编排 DSL 节点。
 */
@Data
public class WorkflowNode {

    /** 节点唯一标识 */
    private String id;

    /** 节点类型，取值见 {@link WorkflowNodeTypes} */
    private String type;

    /** 节点名称 */
    private String name;

    /** 节点配置：模型、规则集、提示词、outputs、maxRetries、workflowId 等 */
    private Map<String, Object> config;

    /** 画布横坐标 */
    private Integer x;

    /** 画布纵坐标 */
    private Integer y;

    /** 节点级失败策略，为空时沿用流程级配置 */
    private String failStrategy;
}
