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
    /** 执行引擎 LOCAL / DIFY */
    private String engineType;
    /** Dify 应用 ID（engineType=DIFY 或已绑定时返回） */
    private String difyAppId;
    /** 当前流程专属 Dify 画布地址（由后端按代理配置生成） */
    private String difyEmbedUrl;
    /** Dify 应用凭证与嵌入地址是否就绪 */
    private Boolean difyReady;
    /** 仅任务可选流程接口返回：该流程绑定的 Dify 应用已在「工作流应用」侧删除 */
    private Boolean stale;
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
