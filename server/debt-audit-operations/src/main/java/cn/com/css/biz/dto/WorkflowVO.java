package cn.com.css.biz.dto;

import cn.com.css.biz.workflow.dsl.WorkflowDefinition;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作流列表与详情。
 */
@Data
public class WorkflowVO {

    private Long id;
    private String name;
    private String description;
    private String status;
    private String version;
    /** 编排模式 DAG（图形）/ STEP（有序步骤） */
    private String pipelineMode;
    private Integer versionNo;
    private String failStrategy;
    private Integer nodeCount;
    private Integer edgeCount;
    private String publishedBy;
    private LocalDateTime publishedAt;
    /** 步骤编排模式下的步骤列表 */
    private java.util.List<WorkflowStepVO> steps;
    private String updatedBy;
    private LocalDateTime updateTime;
    private LocalDateTime lastRunTime;
    private Integer runCount;

    /** 详情返回 DSL 定义 */
    private WorkflowDefinition definition;
}
