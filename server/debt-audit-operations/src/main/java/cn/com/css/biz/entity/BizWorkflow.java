package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作流定义：DSL v2 画布编排与版本信息。
 */
@Data
@TableName("biz_workflow")
public class BizWorkflow {

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_ENABLED = "ENABLED";
    public static final String STATUS_DISABLED = "DISABLED";

    /** 图形编排：按 nodes/edges 有向无环图执行 */
    public static final String MODE_DAG = "DAG";
    /** 有序步骤编排：按 biz_workflow_step 顺序执行 */
    public static final String MODE_STEP = "STEP";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String description;
    private String status;
    private String version;
    private String pipelineMode;
    private Integer versionNo;
    private LocalDateTime publishedAt;
    private String publishedBy;
    private String failStrategy;
    private Integer nodeCount;
    private Integer edgeCount;
    private String definitionJson;
    private String createdBy;
    private String updatedBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
