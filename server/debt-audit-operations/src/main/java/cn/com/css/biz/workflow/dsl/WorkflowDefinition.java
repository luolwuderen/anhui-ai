package cn.com.css.biz.workflow.dsl;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 编排 DSL v2 定义：有向无环图 + 流程级失败策略。
 */
@Data
public class WorkflowDefinition {

    /** 流程名称（持久化时以流程表名称为准） */
    private String name;

    /** 流程说明 */
    private String description;

    /** 流程级失败策略，默认 ABORT */
    private String failStrategy;

    private List<WorkflowNode> nodes = new ArrayList<>();

    private List<WorkflowEdge> edges = new ArrayList<>();
}
