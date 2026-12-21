package cn.com.css.biz.workflow.dsl;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 有序步骤编排中的一个步骤：节点编码、执行顺序、启用条件、失败策略、画布坐标与节点配置。
 * 执行顺序由 order 决定，画布坐标只影响前端布局。
 */
@Data
public class WorkflowStep {

    private Long id;
    /** 节点编码，对应已注册节点处理器的类型 */
    private String nodeCode;
    private String nodeName;
    private int order;
    /** 启用条件表达式，为空表示始终执行；当前支持 hasKey('上下文键') */
    private String enabledWhen;
    /** 失败策略，为空取节点默认策略 */
    private String policy;
    private Integer layoutX;
    private Integer layoutY;
    private Map<String, Object> config = new LinkedHashMap<>();

    /** 转换为引擎执行使用的节点定义，节点标识即节点编码。 */
    public WorkflowNode toNode() {
        WorkflowNode node = new WorkflowNode();
        node.setId(nodeCode);
        node.setType(nodeCode);
        node.setName(nodeName == null || nodeName.isBlank() ? nodeCode : nodeName);
        node.setConfig(config == null ? new LinkedHashMap<>() : new LinkedHashMap<>(config));
        node.setX(layoutX);
        node.setY(layoutY);
        return node;
    }
}
