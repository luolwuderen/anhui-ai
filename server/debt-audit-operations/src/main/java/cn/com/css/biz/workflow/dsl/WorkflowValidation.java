package cn.com.css.biz.workflow.dsl;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * DSL 校验结果。
 */
@Data
public class WorkflowValidation {

    private boolean valid;

    private int nodeCount;

    private int edgeCount;

    /** 拓扑排序结果，便于前端按执行层级排版 */
    private List<String> topologicalOrder = new ArrayList<>();

    private List<WorkflowIssue> issues = new ArrayList<>();
}
