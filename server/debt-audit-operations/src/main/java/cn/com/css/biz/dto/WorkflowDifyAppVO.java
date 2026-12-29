package cn.com.css.biz.dto;

import lombok.Data;

/**
 * Dify 控制台已有工作流应用的可选项：用于「从工作流应用选择」后自动建 Key 并绑定。
 * 已被其他流程占用时回传占用方，前端据此禁选，避免重复绑定。
 */
@Data
public class WorkflowDifyAppVO {

    private String appId;
    private String name;
    private String mode;
    private String description;
    /** Dify 侧最后更新时间（epoch 秒），0 表示未提供 */
    private Long updatedAt;
    /** 已绑定该应用的本地流程 ID，null 表示未被占用 */
    private Long boundWorkflowId;
    private String boundWorkflowName;
}
