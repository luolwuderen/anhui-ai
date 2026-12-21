package cn.com.css.biz.workflow.dsl;

import lombok.Data;

/**
 * DSL 校验问题项。
 */
@Data
public class WorkflowIssue {

    public static final String ERROR = "ERROR";

    /** 问题编码，便于前端定位 */
    private String code;

    /** 问题描述 */
    private String message;

    /** 关联节点 ID，可为空 */
    private String nodeId;

    /** 级别：ERROR 阻断保存，WARN 仅提示 */
    private String level;

    public static WorkflowIssue error(String code, String message, String nodeId) {
        WorkflowIssue issue = new WorkflowIssue();
        issue.setCode(code);
        issue.setMessage(message);
        issue.setNodeId(nodeId);
        issue.setLevel(ERROR);
        return issue;
    }
}
