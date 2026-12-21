package cn.com.css.biz.workflow.dsl;

import lombok.Data;

import java.util.Map;

/**
 * 编排 DSL 连线：连线同时决定执行顺序与参数映射。
 */
@Data
public class WorkflowEdge {

    /** 上游节点 ID */
    private String from;

    /** 下游节点 ID */
    private String to;

    /** 条件表达式，仅条件分支节点的出线使用；为空表示默认分支 */
    private String condition;

    /** 连线说明，用于画布展示 */
    private String label;

    /** 参数映射：上游输出字段 → 下游入参字段 */
    private Map<String, String> mapping;
}
